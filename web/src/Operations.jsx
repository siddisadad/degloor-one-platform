import React,{useEffect,useState} from 'react';
import {api} from './api';
import {CommunityAdmin} from './Community';
import {EmploymentAdmin} from './Jobs';
import {GrowthAdmin} from './Growth';
import {PlatformAdmin} from './PlatformAdmin';
const money=v=>new Intl.NumberFormat('en-IN',{style:'currency',currency:'INR'}).format(v);
const human=v=>v?.replaceAll('_',' ').toLowerCase().replace(/^./,c=>c.toUpperCase())||'—';
const time=v=>new Date(v).toLocaleString('en-IN',{dateStyle:'medium',timeStyle:'short'});
const short=id=>id.slice(0,8).toUpperCase();

export function SandboxPayment({order,token,onUpdated}){
  const [view,setView]=useState(null),[busy,setBusy]=useState(false),[message,setMessage]=useState('');
  const load=()=>api('/payments/orders/'+order.id,{token}).then(setView);
  useEffect(()=>{load().catch(e=>setMessage(e.message))},[order.id,order.paymentStatus]);
  const pending=view?.attempts.find(a=>a.status==='PENDING');
  async function action(outcome){
    setBusy(true);setMessage('');
    try{
      if(!outcome){await api('/payments/create',{method:'POST',token,body:{orderId:order.id}});await load()}
      else{setView(await api('/payments/sandbox/'+pending.id+'/simulate',{method:'POST',token,body:{outcome}}));await onUpdated()}
    }catch(e){setMessage(e.message)}finally{setBusy(false)}
  }
  return <div className="sandbox-payment"><h4>UPI sandbox payment</h4><p className="muted">Local simulation only. No real UPI transaction, bank account, PIN or payment app is used.</p>
    <div className="total"><span>Amount</span><strong>{money(order.total)}</strong></div>
    {['PENDING','FAILED'].includes(order.paymentStatus)&&order.status==='PLACED'&&(!pending?<button className="primary" disabled={busy} onClick={()=>action(null)}>{order.paymentStatus==='FAILED'?'Retry sandbox payment':'Start sandbox payment'}</button>:<div className="order-actions"><button className="primary" disabled={busy} onClick={()=>action('SUCCESS')}>Simulate success</button><button className="outline" disabled={busy} onClick={()=>action('FAILED')}>Simulate failure</button></div>)}
    {view&&<div className="payment-event-list">{view.attempts.map(a=><div key={a.id}><span>Attempt #{short(a.id)}</span><span className="status">{human(a.status)}</span></div>)}</div>}
    {message&&<p role="alert">{message}</p>}</div>
}
export function DeliveryTracking({id,token,version}){
  const [detail,setDetail]=useState(null),[message,setMessage]=useState('');
  const load=()=>api('/deliveries/'+id,{token}).then(setDetail).catch(e=>setMessage(e.message));
  useEffect(()=>{load()},[id,version]);
  return <section className="tracking"><div className="section-title"><h4>Platform delivery</h4><button className="text-button" onClick={load}>Refresh tracking</button></div>
    {detail&&<><p><span className="status">{human(detail.summary.status)}</span>{detail.summary.partnerName&&<> · {detail.summary.partnerName}</>}</p>
    <ol className="order-history">{detail.history.map((h,i)=><li key={i}><strong>{human(h.event)}</strong><span>{time(h.at)}</span></li>)}</ol></>}{message&&<p role="alert">{message}</p>}</section>
}
export function PartnerPortal({session}){
  const token=session.accessToken,[partner,setPartner]=useState(null),[loaded,setLoaded]=useState(false),[cities,setCities]=useState([]),[assignments,setAssignments]=useState([]),[detail,setDetail]=useState(null),[busy,setBusy]=useState(false),[message,setMessage]=useState(''),[cash,setCash]=useState(false),[page,setPage]=useState(0);
  const loadProfile=()=>api('/delivery-partners/me',{token}).then(setPartner).catch(e=>{if(e.status!==404)setMessage(e.message)}).finally(()=>setLoaded(true));
  const loadAssignments=()=>api('/delivery-partners/me/assignments?page='+page+'&size=20',{token}).then(setAssignments).catch(e=>setMessage(e.message));
  useEffect(()=>{loadProfile();api('/cities').then(setCities).catch(e=>setMessage(e.message))},[token]);
  useEffect(()=>{if(partner?.status==='APPROVED')loadAssignments()},[partner?.status,page,token]);
  useEffect(()=>setCash(false),[detail?.summary.id,detail?.summary.status]);
  async function submit(e){e.preventDefault();setBusy(true);setMessage('');try{setPartner(await api('/delivery-partners/me',{method:'PUT',token,body:Object.fromEntries(new FormData(e.currentTarget))}));setMessage('Profile submitted for review.')}catch(e){setMessage(e.message)}finally{setBusy(false)}}
  async function toggle(){setBusy(true);try{setPartner(await api('/delivery-partners/me/availability',{method:'PUT',token,body:{available:!partner.available}}))}catch(e){setMessage(e.message)}finally{setBusy(false)}}
  async function open(id){setMessage('');try{setDetail(await api('/deliveries/'+id,{token}))}catch(e){setMessage(e.message)}}
  async function action(endpoint,body){setBusy(true);setMessage('');try{let result=await api('/deliveries/'+detail.summary.id+endpoint,{method:'POST',token,body});setDetail(body.accept===false?null:result);await loadAssignments()}catch(e){setMessage(e.message)}finally{setBusy(false)}}
  if(!loaded)return <div className="panel">Loading courier profile…</div>;
  const d=detail?.summary;
  return <><div className="section-title"><div><h1>Delivery partner workspace</h1><p>Manage your profile, availability and local assignments.</p></div><button className="outline" onClick={()=>{loadProfile();if(partner?.status==='APPROVED')loadAssignments()}}>Refresh</button></div>
    {partner?.status!=='APPROVED'?<section className="panel narrow"><h2>{partner?'Delivery application':'Register as a delivery partner'}</h2>{partner&&<><span className="status">{human(partner.status)}</span>{partner.reviewNote&&<p>{partner.reviewNote}</p>}</>}<form className="form" onSubmit={submit} key={partner?.status||'new'}><label>City<select aria-label="City" name="cityId" required defaultValue={partner?.cityId}>{cities.map(c=><option key={c.id} value={c.id}>{c.name}</option>)}</select></label><label>Contact mobile<input name="phone" required pattern="[6-9][0-9]{9}" defaultValue={partner?.phone}/></label><label>Vehicle type<input name="vehicle" required maxLength="100" placeholder="e.g. Bicycle" defaultValue={partner?.vehicle}/></label><button className="primary" disabled={busy||!cities.length}>Submit for verification</button></form><p className="muted">Assignments are restricted to administrator-approved profiles.</p></section>:<>
    <section className="panel courier-status"><div><strong>{partner.displayName}</strong><p>{partner.cityName} · {partner.vehicle} · Verified profile</p></div><button className={partner.available?'primary':'outline'} disabled={busy} onClick={toggle}>{partner.available?'Available — go offline':'Offline — go available'}</button></section>
    <div className="marketplace-layout"><section className="panel"><h2>My assignments</h2>{!assignments.length&&<p>No assignments yet.</p>}<div className="order-list">{assignments.map(a=><button className={'order-summary'+(d?.id===a.id?' selected':'')} key={a.id} onClick={()=>open(a.id)}><div><strong>{a.businessName}</strong><small>#{short(a.orderId)} · {a.zoneName}</small></div><span className="status">{human(a.status)}</span></button>)}</div><div className="order-actions"><button className="outline" disabled={page===0} onClick={()=>setPage(x=>x-1)}>Previous</button><span>Page {page+1}</span><button className="outline" disabled={assignments.length<20} onClick={()=>setPage(x=>x+1)}>Next</button></div></section>
    {d&&<section className="panel"><div className="section-title"><h2>Assignment #{short(d.id)}</h2><span className="status">{human(d.status)}</span></div><p>{d.businessName} · order {human(d.orderStatus)}</p><p>{human(d.paymentMethod)} · {human(d.paymentStatus)} · {money(d.total)}</p>
    {detail.pickupAddress&&<div className="address-snapshot"><strong>Pickup</strong><p>{detail.pickupAddress}</p></div>}{detail.deliveryAddress&&<div className="address-snapshot"><strong>Delivery</strong><p>{detail.deliveryAddress.recipientName} · {detail.deliveryAddress.phone}</p><p>{detail.deliveryAddress.line1}, {detail.deliveryAddress.line2} {detail.deliveryAddress.area}, {detail.deliveryAddress.postalCode}</p></div>}
    <ol className="order-history">{detail.history.map((h,i)=><li key={i}><strong>{human(h.event)}</strong><span>{time(h.at)}</span></li>)}</ol>
    {d.status==='ASSIGNED'&&<div className="order-actions"><button className="primary" disabled={busy} onClick={()=>action('/accept',{accept:true})}>Accept assignment</button><button className="outline" disabled={busy} onClick={()=>action('/accept',{accept:false})}>Decline</button></div>}
    {d.status==='ACCEPTED'&&<><button className="primary" disabled={busy||d.orderStatus!=='READY'} onClick={()=>action('/status',{status:'PICKED_UP',cashCollected:false})}>Confirm pickup</button>{d.orderStatus!=='READY'&&<p>Wait for the business to mark the order ready. Refresh to check.</p>}</>}
    {d.status==='PICKED_UP'&&<button className="primary" disabled={busy} onClick={()=>action('/status',{status:'IN_TRANSIT',cashCollected:false})}>Mark in transit</button>}
    {d.status==='IN_TRANSIT'&&<>{d.paymentMethod!=='UPI_SANDBOX'&&<label className="check"><input type="checkbox" checked={cash} onChange={e=>setCash(e.target.checked)}/> Confirm full cash collection</label>}<button className="primary" disabled={busy||(d.paymentMethod!=='UPI_SANDBOX'&&!cash)} onClick={()=>action('/status',{status:'DELIVERED',cashCollected:d.paymentMethod!=='UPI_SANDBOX'&&cash})}>Confirm delivery</button></>}
    <button className="text-button" onClick={()=>open(d.id)}>Refresh assignment</button></section>}</div></>}
    {message&&<p role="status" className="feedback">{message}</p>}</>
}

export function AdminOperations({session}){
  const token=session.accessToken,[tab,setTab]=useState('platform');
  return <><h1>Platform operations</h1><div className="categories ops-tabs">{[['platform','Administration & security'],['payments','Payment ledger'],['zones','Delivery zones'],['partners','Partner verification'],['dispatch','Dispatch queue'],['community','Services & support'],['employment','Jobs & employment'],['growth','Business growth']].map(([id,label])=><button key={id} className={tab===id?'active':''} onClick={()=>setTab(id)}>{label}</button>)}</div>
  {tab==='platform'?<PlatformAdmin session={session}/>:tab==='payments'?<PaymentLedger token={token}/>:tab==='zones'?<ZoneEditor token={token}/>:tab==='partners'?<PartnerReview token={token}/>:tab==='dispatch'?<Dispatch token={token}/>:tab==='employment'?<EmploymentAdmin session={session}/>:tab==='growth'?<GrowthAdmin session={session}/>:<CommunityAdmin session={session}/>}</>
}
function Pager({page,setPage,count}){return <div className="order-actions"><button className="outline" disabled={!page} onClick={()=>setPage(p=>p-1)}>Previous</button><span>Page {page+1}</span><button className="outline" disabled={count<20} onClick={()=>setPage(p=>p+1)}>Next</button></div>}
function PaymentLedger({token}){
  const [list,setList]=useState([]),[detail,setDetail]=useState(null),[status,setStatus]=useState(''),[page,setPage]=useState(0),[message,setMessage]=useState('');
  const load=()=>api('/admin/payments?status='+status+'&page='+page+'&size=20',{token}).then(setList).catch(e=>setMessage(e.message));
  useEffect(()=>{load()},[status,page]);async function open(id){try{setDetail(await api('/admin/payments/'+id,{token}))}catch(e){setMessage(e.message)}}
  return <div className="marketplace-layout"><section className="panel"><div className="section-title"><h2>Payment ledger</h2><button className="text-button" onClick={load}>Refresh</button></div><label>Payment state<select value={status} onChange={e=>{setStatus(e.target.value);setPage(0)}}>{['','PENDING','SUCCESS','FAILED','COLLECTED','CANCELLED'].map(s=><option key={s} value={s}>{s?human(s):'All'}</option>)}</select></label><div className="order-list">{list.map(p=><button className="order-summary" key={p.orderId} onClick={()=>open(p.orderId)}><div><strong>#{short(p.orderId)} · {human(p.method)}</strong><small>{money(p.amount)}</small></div><span className="status">{human(p.status)}</span></button>)}</div>{!list.length&&<p>No matching payments.</p>}<Pager page={page} setPage={setPage} count={list.length}/></section>
    {detail&&<section className="panel"><h2>Order #{short(detail.payment.orderId)}</h2><p>{money(detail.payment.amount)} · {human(detail.payment.status)}</p><h3>Attempts</h3>{detail.attempts.map(a=><div className="order-line" key={a.id}><span>#{short(a.id)} · {human(a.provider)}</span><span>{human(a.status)}</span></div>)}<h3>Verified sandbox events</h3>{detail.transactions.map(t=><div className="event-record" key={t.eventId}><strong>{human(t.outcome)} · {money(t.amountMinor/100)}</strong><small>Reference: {t.providerReference}</small><small>{time(t.receivedAt)}</small></div>)}{!detail.transactions.length&&<p>No gateway event recorded.</p>}<p className="muted">Read-only ledger. Local sandbox entries are not real bank settlements.</p></section>}{message&&<p role="alert">{message}</p>}</div>
}
function ZoneEditor({token}){
  const [zones,setZones]=useState([]),[cities,setCities]=useState([]),[edit,setEdit]=useState(null),[message,setMessage]=useState(''),[busy,setBusy]=useState(false);
  const load=()=>api('/admin/delivery-zones',{token}).then(setZones).catch(e=>setMessage(e.message));
  useEffect(()=>{load();api('/cities').then(setCities).catch(e=>setMessage(e.message))},[]);
  async function save(e){e.preventDefault();const f=new FormData(e.currentTarget);setBusy(true);try{await api('/admin/delivery-zones/'+f.get('cityId')+'/'+f.get('pin'),{method:'PUT',token,body:{name:f.get('name'),fee:f.get('fee'),active:f.has('active')}});setEdit(null);setMessage('Delivery zone saved.');await load()}catch(e){setMessage(e.message)}finally{setBusy(false)}}
  return <div className="marketplace-layout"><section className="panel"><h2>{edit?'Edit zone':'Create delivery zone'}</h2><form className="form" onSubmit={save} key={edit?.id||'new'}><label>City<select aria-label="City" name="cityId" defaultValue={edit?.cityId}>{cities.map(c=><option value={c.id} key={c.id}>{c.name}</option>)}</select></label><label>PIN code<input required name="pin" pattern="[1-9][0-9]{5}" defaultValue={edit?.postalCode}/></label><label>Zone name<input required name="name" maxLength="100" defaultValue={edit?.name}/></label><label>Flat delivery fee (₹)<input name="fee" type="number" min="0" max="1000" step=".01" required defaultValue={edit?.fee??0}/></label><label className="check"><input name="active" type="checkbox" defaultChecked={edit?.active??true}/> Enable platform delivery</label><button className="primary" disabled={busy||!cities.length}>Save zone</button>{edit&&<button type="button" className="text-button" onClick={()=>setEdit(null)}>New zone</button>}</form></section><section className="panel"><h2>Serviceability</h2>{zones.map(z=><div className="order-line" key={z.id}><span>{z.cityName} · {z.postalCode}<br/>{z.name} · {money(z.fee)} · {z.active?'Active':'Disabled'}</span><button className="text-button" onClick={()=>setEdit(z)}>Edit</button></div>)}{!zones.length&&<p>No delivery zones configured.</p>}</section>{message&&<p role="status">{message}</p>}</div>
}
function PartnerReview({token}){
  const [items,setItems]=useState([]),[status,setStatus]=useState('PENDING'),[page,setPage]=useState(0),[message,setMessage]=useState(''),[busy,setBusy]=useState(false);
  const load=()=>api('/admin/delivery-partners?status='+status+'&page='+page+'&size=20',{token}).then(setItems).catch(e=>setMessage(e.message));
  useEffect(()=>{load()},[status,page]);
  async function review(e,p){e.preventDefault();setBusy(true);try{await api('/admin/delivery-partners/'+p.userId+'/verification',{method:'POST',token,body:Object.fromEntries(new FormData(e.currentTarget))});setMessage('Verification recorded.');await load()}catch(e){setMessage(e.message)}finally{setBusy(false)}}
  return <section className="panel"><div className="section-title"><h2>Delivery partner verification</h2><button className="text-button" onClick={load}>Refresh</button></div><label>Filter<select value={status} onChange={e=>{setStatus(e.target.value);setPage(0)}}>{['PENDING','APPROVED','REJECTED',''].map(s=><option key={s} value={s}>{s?human(s):'All'}</option>)}</select></label>{items.map(p=><section className="review-row" key={p.userId}><h3>{p.displayName} · {human(p.status)}</h3><p>{p.cityName} · {p.vehicle} · {p.phone}</p>{p.status==='PENDING'&&<form className="form" onSubmit={e=>review(e,p)}><label>Decision<select aria-label="Decision" name="decision"><option>APPROVED</option><option>REJECTED</option></select></label><label>Note<textarea name="note" maxLength="500"/></label><button className="primary" disabled={busy}>Save partner decision</button></form>}</section>)}{!items.length&&<p>No matching profiles.</p>}<Pager page={page} setPage={setPage} count={items.length}/>{message&&<p role="status">{message}</p>}</section>
}
function Dispatch({token}){
  const [items,setItems]=useState([]),[partners,setPartners]=useState([]),[status,setStatus]=useState('CREATED'),[page,setPage]=useState(0),[message,setMessage]=useState(''),[busy,setBusy]=useState(false);
  const load=()=>Promise.all([api('/admin/deliveries?status='+status+'&page='+page+'&size=20',{token}).then(setItems),api('/admin/delivery-partners?status=APPROVED&size=100',{token}).then(setPartners)]).catch(e=>setMessage(e.message));
  useEffect(()=>{load()},[status,page]);
  async function assign(e,id){e.preventDefault();const partnerId=new FormData(e.currentTarget).get('partnerId');setBusy(true);try{await api('/admin/deliveries/'+id+'/assign',{method:'POST',token,body:{partnerId}});setMessage('Delivery assigned.');await load()}catch(e){setMessage(e.message)}finally{setBusy(false)}}
  return <section className="panel"><div className="section-title"><h2>Dispatch queue</h2><button className="text-button" onClick={load}>Refresh</button></div><label>Delivery state<select value={status} onChange={e=>{setStatus(e.target.value);setPage(0)}}>{['CREATED','ASSIGNED','ACCEPTED','PICKED_UP','IN_TRANSIT','DELIVERED','CANCELLED',''].map(s=><option key={s} value={s}>{s?human(s):'All'}</option>)}</select></label>{items.map(d=><section className="review-row" key={d.id}><h3>{d.businessName} · #{short(d.orderId)}</h3><p>{d.zoneName} · {human(d.status)} · order {human(d.orderStatus)}</p><p>{d.partnerName||'Unassigned'} · {human(d.paymentMethod)} · {money(d.total)}</p>{d.status==='CREATED'&&['ACCEPTED','PREPARING','READY'].includes(d.orderStatus)&&<form className="form" onSubmit={e=>assign(e,d.id)}><label>Available partner<select aria-label="Available partner" name="partnerId" required><option value="">Select partner</option>{partners.filter(p=>p.available).map(p=><option key={p.userId} value={p.userId}>{p.displayName} · {p.cityName}</option>)}</select></label><button className="primary" disabled={busy}>Assign delivery</button></form>}</section>)}{!items.length&&<p>No matching deliveries.</p>}<Pager page={page} setPage={setPage} count={items.length}/>{message&&<p role="status">{message}</p>}</section>
}
