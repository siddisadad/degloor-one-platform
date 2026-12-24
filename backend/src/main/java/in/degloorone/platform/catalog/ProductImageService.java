package in.degloorone.platform.catalog;

import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import javax.imageio.*;
import javax.imageio.stream.ImageInputStream;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ProductImageService {
    private static final int MAX_BYTES=2*1024*1024;
    private final JdbcTemplate db;
    public ProductImageService(JdbcTemplate db){this.db=db;}
    public record Image(String mediaType,byte[] content){}
    private void requireOwner(UUID user,UUID product){
        if(db.query("SELECT p.id FROM products p JOIN businesses b ON b.id=p.business_id WHERE p.id=? AND b.owner_id=? AND b.status='APPROVED' FOR UPDATE OF p",
            (r,n)->r.getObject(1,UUID.class),product,user).isEmpty())
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Approved business ownership required");
    }
    public Image publicImage(UUID id){
        return db.query("SELECT i.media_type,i.content FROM product_images i JOIN products p ON p.id=i.product_id JOIN businesses b ON b.id=p.business_id WHERE p.id=? AND p.published AND b.status='APPROVED'",
            (r,n)->new Image(r.getString(1),r.getBytes(2)),id).stream().findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Image not found"));
    }
    @Transactional public void put(UUID user,UUID product,MultipartFile file){
        requireOwner(user,product);
        if(file.isEmpty()||file.getSize()>MAX_BYTES)throw invalid("Use a JPEG or PNG image of at most 2 MB");
        Image clean=normalize(file);
        db.update("INSERT INTO product_images(product_id,media_type,content) VALUES (?,?,?) ON CONFLICT(product_id) DO UPDATE SET media_type=excluded.media_type,content=excluded.content,updated_at=now()",product,clean.mediaType(),clean.content());
    }
    @Transactional public void delete(UUID user,UUID product){
        requireOwner(user,product);db.update("DELETE FROM product_images WHERE product_id=?",product);
    }
    private static Image normalize(MultipartFile file){
        // Inspect actual format/dimensions before decoding; re-encode to remove metadata and embedded payloads.
        try(InputStream stream=file.getInputStream();ImageInputStream input=ImageIO.createImageInputStream(stream)){
            if(input==null)throw invalid("Invalid image");
            Iterator<ImageReader> readers=ImageIO.getImageReaders(input);
            if(!readers.hasNext())throw invalid("Use a JPEG or PNG image");
            ImageReader reader=readers.next();
            try{
                String format=reader.getFormatName().toLowerCase(Locale.ROOT);
                if(!Set.of("jpeg","png").contains(format))throw invalid("Use a JPEG or PNG image");
                reader.setInput(input,true,true);
                int w=reader.getWidth(0),h=reader.getHeight(0);
                if(w<1||h<1||w>4096||h>4096||(long)w*h>12000000)throw invalid("Image dimensions exceed the limit");
                BufferedImage image=reader.read(0);
                ByteArrayOutputStream output=new ByteArrayOutputStream();
                if(!ImageIO.write(image,format,output)||output.size()>MAX_BYTES)throw invalid("Processed image exceeds 2 MB; choose a smaller image");
                return new Image(format.equals("jpeg")?"image/jpeg":"image/png",output.toByteArray());
            }finally{reader.dispose();}
        }catch(IOException|IllegalArgumentException e){throw invalid("Unable to decode image; use a valid JPEG or PNG");}
    }
    private static ResponseStatusException invalid(String message){return new ResponseStatusException(HttpStatus.BAD_REQUEST,message);}
}
