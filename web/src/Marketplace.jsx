import React,{useEffect,useRef,useState} from 'react';
import {api} from './api';
import {SandboxPayment,DeliveryTracking} from './Operations';
import {ReviewComposer} from './Community';

const money=value=>new Intl.NumberFormat('en-IN',{style:'currency',currency:'INR'}).format(value);
const human=value=>value.replaceAll('_',' ').toLowerCase().replace(/^./,c=>c.toUpperCase());
const timestamp=value=>new Date(value).toLocaleString('en-IN',{dateStyle:'medium',timeStyle:'short'});
const imageUrl=id=>'/api/v1/products/'+id+'/image';

export function ProductGrid({products,onAdd}){
  const groups=new Map();
  for(const p of products){
    const key=p.variantGroup?'group:'+p.businessId+':'+p.variantGroup.toLowerCase():'product:'+p.id;
    if(!groups.has(key))groups.set(key,[]);
    groups.get(key).push(p);
  }
  return <div className="cards">{Array.from(groups,([key,options])=><ProductChoice key={key} options={options} onAdd={onAdd}/>)}</div>;
}
function ProductChoice({options,onAdd}){
  const [selected,setSelected]=useState(options.find(p=>p.inStock)?.id||options[0].id),[busy,setBusy]=useState(false),[message,setMessage]=useState('');
  const p=options.find(p=>p.id===selected)||options[0];
  async function add(){setBusy(true);setMessage('');try{await onAdd(p);setMessage('Added to your cart.');}catch(e){setMessage(e.message)}finally{setBusy(false)}}
  return <article className="product-card marketplace-product">
    {p.hasImage&&<img className="product-image" src={imageUrl(p.id)} alt={p.name} loading="lazy"/>}
    <span className="eyebrow">{p.category}</span><h3>{p.variantGroup||p.name}</h3>
    {options.length>1?<label className="variant-selector">Choose variant<select value={p.id} onChange={e=>{setSelected(e.target.value);setMessage('')}}>{options.map(v=><option key={v.id} value={v.id}>{v.variantLabel} · {money(v.price)}{!v.inStock?' — unavailable':''}</option>)}</select></label>:p.variantLabel&&<p className="variant">{p.variantLabel}</p>}
    <p>{p.description}</p><div className="product-price"><strong>{money(p.price)}</strong><span className="stock">{p.inStock?'In stock':'Out of stock'}</span></div>
    <button className="primary" disabled={!p.inStock||busy} onClick={add}>{busy?'Adding…':'Add to cart'}</button>
    {message&&<p className="inline-feedback" role="status">{message}</p>}
  </article>;
}
export function ProductPhoto({product,token,onSaved}){
  const [busy,setBusy]=useState(false),[message,setMessage]=useState(''),[version,setVersion]=useState(0);
  async function upload(e){
    e.preventDefault();const form=e.currentTarget;const data=new FormData(form);setBusy(true);setMessage('');
    try{await api('/products/'+product.id+'/image',{method:'PUT',body:data,token});setVersion(v=>v+1);setMessage('Image saved.');form.reset();onSaved();}
    catch(err){setMessage(err.message)}finally{setBusy(false)}
  }
  async function remove(){setBusy(true);try{await api('/products/'+product.id+'/image',{method:'DELETE',token});setMessage('Image removed.');onSaved()}catch(e){setMessage(e.message)}finally{setBusy(false)}}
  return <details className="photo-editor"><summary>Product image{product.hasImage?' · Saved':''}</summary>
    {product.hasImage&&product.published&&<img src={imageUrl(product.id)+'?v='+version} alt={product.name} className="photo-preview"/>}
    <form className="form" onSubmit={upload}><label>Upload JPEG or PNG (max 2 MB)<input name="file" type="file" accept="image/jpeg,image/png" required/></label><button className="outline" disabled={busy}>Upload image</button></form>
    {product.hasImage&&<button className="text-button" disabled={busy} onClick={remove}>Remove image</button>}{message&&<p role="status">{message}</p>}
  </details>;
}
export function CartPage({session,onAccount,onExplore,onOrdered}){
  const token=session.accessToken;
  const [cart,setCart]=useState(null),[addresses,setAddresses]=useState([]),[addressId,setAddressId]=useState(''),[fulfillment,setFulfillment]=useState('DELIVERY'),[busy,setBusy]=useState(false),[message,setMessage]=useState('');
  const [payment,setPayment]=useState('CASH'),[sandbox,setSandbox]=useState(false),[zone,setZone]=useState(null);
  const request=useRef(null);
  const refreshZone=()=>addressId?api('/delivery/options?addressId='+encodeURIComponent(addressId),{token}).then(setZone):Promise.resolve(setZone(null));
  useEffect(()=>{api('/payments/options',{token}).then(x=>setSandbox(x.sandboxEnabled)).catch(e=>setMessage(e.message))},[token]);
  useEffect(()=>{let active=true;setZone(null);if(addressId)api('/delivery/options?addressId='+encodeURIComponent(addressId),{token}).then(x=>{if(active)setZone(x)}).catch(e=>{if(active)setMessage(e.message)});return()=>{active=false}},[addressId,token]);
  const fee=fulfillment==='PLATFORM_DELIVERY'?(zone?.platformFee??0):0;
  const load=()=>api('/cart',{token}).then(setCart);
  useEffect(()=>{load().catch(e=>setMessage(e.message));api('/users/me/addresses',{token}).then(rows=>{setAddresses(rows);setAddressId((rows.find(x=>x.isDefault)||rows[0])?.id||'')}).catch(e=>setMessage(e.message))},[token]);
  async function change(item,quantity){setBusy(true);setMessage('');try{if(quantity===0){await api('/cart/items/'+item.id,{method:'DELETE',token});await load()}else setCart(await api('/cart/items/'+item.id,{method:'PUT',body:{quantity},token}));}catch(e){setMessage(e.message);await load().catch(()=>{})}finally{setBusy(false)}}
  async function checkout(){
    setBusy(true);setMessage('');
    const fields={quote:cart.quote,fulfillment:fulfillment==='PICKUP'?'PICKUP':'DELIVERY',addressId:fulfillment==='PICKUP'?null:addressId,deliveryMode:fulfillment==='DELIVERY'?'BUSINESS_DELIVERY':fulfillment,paymentMethod:payment,expectedDeliveryFee:fee}, signature=JSON.stringify(fields);
    if(request.current?.signature!==signature)request.current={signature,key:crypto.randomUUID()};
    try{const order=await api('/orders',{method:'POST',token,body:{...fields,idempotencyKey:request.current.key}});onOrdered(order.summary.id)}
    catch(e){setMessage(e.message);if(e.status===409||e.status===400){await load().catch(()=>{});await refreshZone().catch(()=>{})}}finally{setBusy(false)}
  }
  return <><div className="section-title"><h1>Shopping cart</h1><button className="text-button" onClick={onExplore}>Continue shopping →</button></div>
  {!cart?<div className="empty">Loading cart…<button className="text-button" onClick={()=>load().catch(e=>setMessage(e.message))}>Retry</button></div>:!cart.items.length?<div className="empty">Your cart is empty.<button className="primary" onClick={onExplore}>Explore local products</button></div>:<div className="marketplace-layout">
    <section className="panel"><h2>{cart.items[0].businessName}</h2><p>One business per checkout.</p>
    {cart.items.map(item=><div className="cart-row" key={item.id}><div><strong>{item.name}</strong>{item.variantLabel&&<p>{item.variantLabel}</p>}<p>{money(item.unitPrice)} each</p>{!item.available&&<span className="unavailable">Unavailable — remove or adjust</span>}</div><div className="quantity"><button aria-label={'Decrease '+item.name} disabled={busy} onClick={()=>change(item,item.quantity-1)}>−</button><span>{item.quantity}</span><button aria-label={'Increase '+item.name} disabled={busy||item.quantity>=99||!item.available} onClick={()=>change(item,item.quantity+1)}>+</button></div><div><strong>{money(item.unitPrice*item.quantity)}</strong><button className="text-button" disabled={busy} onClick={()=>change(item,0)}>Remove</button></div></div>)}
    </section>
    <section className="panel checkout"><h2>Checkout</h2><label>Fulfillment<select aria-label="Fulfillment" value={fulfillment} onChange={e=>setFulfillment(e.target.value)}><option value="DELIVERY">Business delivery</option><option value="PLATFORM_DELIVERY">Platform delivery</option><option value="PICKUP">Pick up at business</option></select></label>
    {fulfillment!=='PICKUP'&&<><label>Delivery address<select aria-label="Delivery address" value={addressId} onChange={e=>setAddressId(e.target.value)}><option value="">Select an address</option>{addresses.map(a=><option value={a.id} key={a.id}>{a.label} · {a.line1}, {a.area}</option>)}</select></label><button className="text-button" onClick={onAccount}>Manage saved addresses</button></>}
    {fulfillment==='PLATFORM_DELIVERY'&&<p className="muted">{!addressId?'Choose an address to check availability.':!zone?'Checking delivery zone…':zone.platformAvailable?zone.zoneName+' · '+money(zone.platformFee):'Platform delivery is unavailable for this PIN.'}<button className="text-button" onClick={()=>refreshZone().catch(e=>setMessage(e.message))}>Refresh quote</button></p>}
    <label>Payment method<select aria-label="Payment method" value={payment} onChange={e=>setPayment(e.target.value)}><option value="CASH">{fulfillment==='PICKUP'?'Cash on pickup':'Cash on delivery'}</option>{sandbox&&<option value="UPI_SANDBOX">UPI sandbox (simulation)</option>}</select></label>
    <div className="checkout-payment"><span>Merchandise</span><strong>{money(cart.subtotal)}</strong></div>{cart.appliedOffer&&<div className="checkout-payment discount-line"><span>{cart.appliedOffer.title}</span><strong>−{money(cart.discountAmount)}</strong></div>}<div className="checkout-payment"><span>Delivery fee</span><strong>{money(fee)}</strong></div><div className="total"><span>Order total</span><strong>{money(Number(cart.netSubtotal??cart.subtotal)+Number(fee))}</strong></div>
    <p className="muted">Development checkout: no tax calculation or real online payment. Platform delivery fees are based on configured PIN zones.</p>
    <button className="primary" disabled={busy||!cart.checkoutReady||(fulfillment!=='PICKUP'&&!addressId)||(fulfillment==='PLATFORM_DELIVERY'&&!zone?.platformAvailable)} onClick={checkout}>{busy?'Please wait…':payment==='UPI_SANDBOX'?'Place sandbox order':'Place cash order'}</button></section>
  </div>}{message&&<p role="alert" className="feedback">{message}</p>}</>;
}
const nextActions=(status,fulfillment)=>{
  switch(status){
    case 'PLACED':return ['ACCEPTED','CANCELLED'];
    case 'ACCEPTED':return ['PREPARING','CANCELLED'];
    case 'PREPARING':return ['READY','CANCELLED'];
    case 'READY':return [fulfillment==='DELIVERY'?'OUT_FOR_DELIVERY':'COMPLETED','CANCELLED'];
    case 'OUT_FOR_DELIVERY':return ['COMPLETED'];
    default:return [];
  }
};
function OrderDetail({order,owner,onAction,busy,token,onUpdated,session,onSupport}){
  const s=order.summary,[cash,setCash]=useState(false);
  useEffect(()=>setCash(false),[s.id,s.status]);
  const prepaid=s.paymentMethod==='UPI_SANDBOX';
  let actions=owner?nextActions(s.status,s.fulfillment):s.status==='PLACED'?['CANCELLED']:[];
  if(prepaid){actions=actions.filter(a=>s.paymentStatus==='SUCCESS'?a!=='CANCELLED':a==='CANCELLED')}
  if(s.deliveryMode==='PLATFORM_DELIVERY')actions=actions.filter(a=>!['OUT_FOR_DELIVERY','COMPLETED'].includes(a));
  return <section className="panel order-detail"><div className="section-title"><h3>Order {s.id.slice(0,8).toUpperCase()}</h3><span className="status">{human(s.status)}</span></div>
    <p>{owner?s.customerName:s.businessName} · {timestamp(s.createdAt)}</p>
    <div className="order-meta"><div><strong>Fulfillment</strong><span>{human(s.deliveryMode||s.fulfillment)}</span></div><div><strong>Payment</strong><span>{human(s.paymentMethod)} · {human(s.paymentStatus)}</span></div></div>
    {order.deliveryAddress&&<div className="address-snapshot"><strong>Delivery address</strong><p>{order.deliveryAddress.recipientName} · {order.deliveryAddress.phone}</p><p>{order.deliveryAddress.line1}, {order.deliveryAddress.line2&&order.deliveryAddress.line2+', '}{order.deliveryAddress.area} · {order.deliveryAddress.postalCode}</p></div>}
    {order.items.map(i=><div className="order-line" key={i.productId}><span>{i.name}{i.variantLabel?' · '+i.variantLabel:''} × {i.quantity}</span><strong>{money(i.unitPrice*i.quantity)}</strong></div>)}
    {Number(s.discountAmount)>0&&<div className="order-line discount-line"><span>{s.offerTitle||"Basket discount"}</span><strong>−{money(s.discountAmount)}</strong></div>}<div className="order-line"><span>Delivery fee</span><strong>{money(s.deliveryFee||0)}</strong></div><div className="total"><span>Total</span><strong>{money(s.total??s.subtotal)}</strong></div>
    {s.deliveryId&&<DeliveryTracking id={s.deliveryId} token={token} version={s.deliveryStatus}/>}
    {!owner&&prepaid&&<SandboxPayment order={s} token={token} onUpdated={onUpdated}/>}
    <h4>Status history</h4><ol className="order-history">{order.history.map((h,i)=><li key={i}><strong>{human(h.status)}</strong><span>{timestamp(h.at)}</span></li>)}</ol>
    {actions.includes('COMPLETED')&&!prepaid&&<label className="check"><input type="checkbox" checked={cash} onChange={e=>setCash(e.target.checked)}/> Confirm the full cash amount was collected</label>}
    <div className="order-actions">{actions.map(action=><button key={action} className={action==='CANCELLED'?'outline':'primary'} disabled={busy||(action==='COMPLETED'&&!prepaid&&!cash)} onClick={()=>{if(action!=='CANCELLED'||window.confirm('Cancel this order?'))onAction(action,action==='COMPLETED'&&!prepaid&&cash)}}>{action==='CANCELLED'?'Cancel order':action==='COMPLETED'?'Complete order':human(action)}</button>)}</div>
    {!owner&&s.status==='COMPLETED'&&<ReviewComposer session={session} orderId={s.id}/>}
    {onSupport&&<button className="text-button" onClick={()=>onSupport({orderId:s.id})}>Get support for this order</button>}
  </section>;
}
export function Orders({session,business,initialOrderId,onSupport}){
  const token=session.accessToken,owner=Boolean(business),base=owner?'/businesses/'+business.id+'/orders':'/orders';
  const [orders,setOrders]=useState([]),[page,setPage]=useState(0),[selected,setSelected]=useState(null),[message,setMessage]=useState(''),[busy,setBusy]=useState(false);
  const load=()=>api(base+'?page='+page+'&size=20',{token}).then(setOrders);
  async function open(id){setMessage('');try{setSelected(await api(base+'/'+id,{token}))}catch(e){setMessage(e.message)}}
  useEffect(()=>{load().catch(e=>setMessage(e.message))},[base,page,token]);
  useEffect(()=>{if(initialOrderId)open(initialOrderId)},[initialOrderId]);
  async function action(status,cashCollected){
    setBusy(true);setMessage('');
    try{const path=base+'/'+selected.summary.id+(owner?'/status':'/cancel');setSelected(await api(path,{method:'POST',token,...(owner?{body:{status,cashCollected}}:{})}));await load();}
    catch(e){const msg=e.message;await open(selected.summary.id);setMessage(msg)}finally{setBusy(false)}
  }
  return <div className={owner?'owner-orders':'orders-page'}><div className="section-title"><h2>{owner?'Business orders':'My orders'}</h2><button className="text-button" onClick={()=>{load().catch(e=>setMessage(e.message));if(selected)open(selected.summary.id)}}>Refresh</button></div>
    {!orders.length?<div className="empty">No orders on this page.</div>:<div className="order-list">{orders.map(s=><button key={s.id} className={'order-summary'+(selected?.summary.id===s.id?' selected':'')} onClick={()=>open(s.id)}><div><strong>{owner?s.customerName:s.businessName}</strong><small>{timestamp(s.createdAt)} · #{s.id.slice(0,8)}</small></div><div><strong>{money(s.total??s.subtotal)}</strong><span className="status">{human(s.status)}</span></div></button>)}</div>}
    <div className="order-actions"><button className="outline" disabled={page===0} onClick={()=>setPage(p=>p-1)}>Previous</button><span>Page {page+1}</span><button className="outline" disabled={orders.length<20} onClick={()=>setPage(p=>p+1)}>Next</button></div>
    {selected&&<OrderDetail order={selected} owner={owner} onAction={action} busy={busy} token={token} session={session} onSupport={onSupport} onUpdated={async()=>{await open(selected.summary.id);await load()}}/>}
    {message&&<p role="alert" className="feedback">{message}</p>}
  </div>;
}
