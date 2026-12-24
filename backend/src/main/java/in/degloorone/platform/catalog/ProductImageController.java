package in.degloorone.platform.catalog;

import in.degloorone.platform.auth.AuthService;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/products/{id}/image")
public class ProductImageController {
    private final ProductImageService images;
    public ProductImageController(ProductImageService images){this.images=images;}
    @GetMapping
    ResponseEntity<byte[]> get(@PathVariable UUID id){
        var image=images.publicImage(id);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(image.mediaType()))
            .cacheControl(CacheControl.noCache()).header("X-Content-Type-Options","nosniff").body(image.content());
    }
    @PutMapping(consumes=MediaType.MULTIPART_FORM_DATA_VALUE) @ResponseStatus(HttpStatus.NO_CONTENT)
    void put(@AuthenticationPrincipal AuthService.User user,@PathVariable UUID id,@RequestPart("file") MultipartFile file){
        images.put(user.id(),id,file);
    }
    @DeleteMapping @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal AuthService.User user,@PathVariable UUID id){images.delete(user.id(),id);}
}
