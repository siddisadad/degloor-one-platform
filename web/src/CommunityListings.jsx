import React,{useEffect,useState} from 'react';
import {api,query} from './api';

const sourceDate=value=>new Date(value+'T12:00:00').toLocaleDateString('en-IN',{dateStyle:'medium'});

function CommunityListingCard({listing}){
  return <article className="business-card community-listing-card">
    <div className="section-title"><span className="avatar">{listing.name.slice(0,1).toUpperCase()}</span><span className="directory-badge">Not owner-verified</span></div>
    <span className="eyebrow">{listing.category} · {listing.area}</span>
    <h3>{listing.name}</h3>
    <p>{listing.address}</p>
    <small>Source: {listing.sourceName} · checked {sourceDate(listing.sourceCheckedAt)}</small>
    <a href={listing.sourceUrl} target="_blank" rel="noopener noreferrer">Check source details ↗</a>
  </article>;
}

export default function CommunityListings({city,category,refreshKey}){
  const [listings,setListings]=useState([]),[error,setError]=useState(''),[retry,setRetry]=useState(0);
  useEffect(()=>{
    if(!city?.id)return;
    const controller=new AbortController();
    setError('');
    api('/businesses/community?'+query({cityId:city.id,category, size:20}),{signal:controller.signal})
      .then(setListings)
      .catch(e=>{if(e.name!=='AbortError')setError(e.message)});
    return()=>controller.abort();
  },[city?.id,category,refreshKey,retry]);
  if(!error&&!listings.length)return null;
  return <section className="community-directory">
    <div className="section-title"><h2>Community directory</h2><span className="directory-badge">Not owner-verified</span></div>
    <p>These entries come from public sources and have not been claimed or verified by the business owners on Degloor One. Details may be out of date; check the original source before visiting.</p>
    {error?<div className="empty" role="alert"><span>Could not load community listings: {error}</span><button className="text-button" onClick={()=>setRetry(v=>v+1)}>Retry</button></div>:<div className="cards">{listings.map(listing=><CommunityListingCard key={listing.id} listing={listing}/>)}</div>}
  </section>;
}
