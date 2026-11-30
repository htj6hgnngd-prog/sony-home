'use strict';
// Strict subset supported by the pinned native client; reject unsupported options.
function parseRealityLink(input) {
  function fail(){throw new Error("Unsupported or invalid VLESS REALITY profile");}
  if(typeof input!=="string"||input.length>4096||/[\u0000-\u001f\u007f]/.test(input))fail();
  const m=/^vless:\/\/([^@/?#]+)@([^:/?#]+):([0-9]{1,5})\?([^#]+)(?:#.*)?$/i.exec(input.trim());if(!m)fail();
  function dec(s){try{return decodeURIComponent(s);}catch(e){fail();}}
  function host(s){return s.length<=253&&s.split(".").every(x=>/^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?$/i.test(x))&&(!/^[0-9.]+$/.test(s)||(s.split(".").length===4&&s.split(".").every(x=>/^(0|[1-9][0-9]{0,2})$/.test(x)&&Number(x)<=255)));}
  const uuid=dec(m[1]).toLowerCase(),node=dec(m[2]).toLowerCase(),port=Number(m[3]);
  if(!/^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/.test(uuid)||!host(node)||port<1||port>65535)fail();
  const q=Object.create(null),allowed=["security","type","sni","pbk","sid","fp","flow","encryption","headerType","spx"];
  for(const p of m[4].split("&")){const k=p.indexOf("=");if(k<1)fail();const key=dec(p.slice(0,k)),val=dec(p.slice(k+1));if(!allowed.includes(key)||Object.prototype.hasOwnProperty.call(q,key)||/[\u0000-\u001f\u007f]/.test(val))fail();q[key]=val;}
  if(q.security!=="reality"||!["tcp","raw"].includes(q.type)||!host(q.sni||"")||q.fp!=="firefox")fail();
  if(!/^(?:[a-fA-F0-9]{64}|[a-zA-Z0-9_-]{42}[AEIMQUYcgkosw048])$/.test(q.pbk||""))fail();
  if(!/^(?:[a-fA-F0-9]{2}){0,8}$/.test(q.sid||""))fail();
  const flow=q.flow||"none";if(!["none","xtls-rprx-vision","xtls-rprx-vision-udp443"].includes(flow))fail();
  if((q.encryption!==undefined&&q.encryption!=="none")||(q.headerType!==undefined&&q.headerType!=="none")||(q.spx!==undefined&&q.spx!==""))fail();
  return {uuid,node,port,sni:q.sni,public_key:q.pbk,short_id:q.sid||"",flow};
}
if(typeof module !== 'undefined') module.exports = parseRealityLink;
