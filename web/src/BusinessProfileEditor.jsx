import React,{useState} from 'react';
import {api} from './api';

export default function BusinessProfileEditor({business,token,onSaved}) {
  const [busy,setBusy]=useState(false),[message,setMessage]=useState(''),[error,setError]=useState('');
  async function submit(e){e.preventDefault();setBusy(true);setMessage('');setError('');try{const updated=await api(`/businesses/${business.id}/profile`,{method:'PUT',token,body:Object.fromEntries(new FormData(e.currentTarget))});onSaved(updated);setMessage('Public profile updated.')}catch(e){setError(e.message+' '+Object.values(e.fieldErrors||{}).join(' '))}finally{setBusy(false)}}
  return <details className="business-profile-editor"><summary>Edit public business profile</summary><p>These details appear on your public listing. Business name, category and address remain protected by the verification workflow.</p><form className="form" onSubmit={submit}><label>Public contact number (optional)<input type="tel" name="publicPhone" inputMode="numeric" pattern="[6-9][0-9]{9}" maxLength="10" defaultValue={business.publicPhone||''}/></label><label>Opening hours (optional)<input name="openingHours" maxLength="200" placeholder="Mon–Sat, 10 AM–8 PM" defaultValue={business.openingHours||''}/></label><label>Description<textarea name="description" maxLength="1000" defaultValue={business.description||''}/></label><button className="primary" disabled={busy}>Save public profile</button></form>{message&&<p role="status">{message}</p>}{error&&<p role="alert">{error}</p>}</details>;
}
