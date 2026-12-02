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
function parseRealityInput(input, fragment = false) {
  function fail() { throw new Error('Unsupported or invalid VLESS REALITY profile'); }
  if (typeof input !== 'string' || input.length > 16000) fail();
  if (input.trimStart().startsWith('{')) {
    const json = JSON.parse(input);
    const outbounds = Array.isArray(json.outbounds) ? json.outbounds.filter(o => o?.protocol === 'vless') : [];
    if (outbounds.length !== 1) fail();
    const [outbound] = outbounds;
    const stream = outbound.streamSettings;
    const reality = stream?.realitySettings;
    const nodes = outbound.settings?.vnext;
    if (!stream || !reality || !Array.isArray(nodes) || nodes.length !== 1) fail();
    const [node] = nodes;
    if (!Array.isArray(node.users) || node.users.length !== 1) fail();
    const [user] = node.users;
    const checkKeys = (value, names) => {
      if (!value || Array.isArray(value) || typeof value !== 'object' ||
          Object.keys(value).some(key => !names.includes(key))) fail();
    };
    checkKeys(stream, ['network', 'security', 'realitySettings', 'tcpSettings', 'rawSettings', 'finalmask']);
    checkKeys(reality, ['fingerprint', 'publicKey', 'serverName', 'shortId', 'spiderX']);
    checkKeys(user, ['id', 'flow', 'encryption', 'level', 'email']);
    for (const settings of [stream.tcpSettings, stream.rawSettings]) {
      if (settings !== undefined) {
        checkKeys(settings, ['header']);
        if (settings.header !== undefined) {
          checkKeys(settings.header, ['type']);
          if (settings.header.type !== 'none') fail();
        }
      }
    }
    const mask = stream.finalmask;
    fragment = mask !== undefined;
    if (fragment) {
      checkKeys(mask, ['tcp']);
      if (!Array.isArray(mask.tcp) || mask.tcp.length !== 1) fail();
      const [rule] = mask.tcp;
      checkKeys(rule, ['type', 'settings']);
      const settings = rule.settings;
      checkKeys(settings, ['lengths', 'delays', 'length', 'delay', 'interval', 'packets']);
      const singleton = (plural, singular, expected) => plural === undefined
        ? singular === expected
        : singular === undefined && Array.isArray(plural) && plural.length === 1 && plural[0] === expected;
      if (rule.type !== 'fragment' || settings.packets !== 'tlshello' ||
          !singleton(settings.lengths, settings.length, '10-20') ||
          !(settings.interval === undefined ? singleton(settings.delays, settings.delay, '0') :
            settings.interval === '10-20' && settings.delay === undefined && settings.delays === undefined)) fail();
    }
    if (typeof user.id !== 'string' || typeof node.address !== 'string' || !Number.isInteger(node.port)) fail();
    const values = {
      security: stream.security, type: stream.network, sni: reality.serverName, pbk: reality.publicKey,
      sid: reality.shortId ?? '', fp: reality.fingerprint === 'qq' ? 'firefox' : reality.fingerprint, flow: user.flow ?? '',
      encryption: user.encryption ?? 'none', spx: reality.spiderX === '/' ? '' : (reality.spiderX ?? '')
    };
    if (Object.values(values).some(value => typeof value !== 'string')) fail();
    const query = Object.entries(values).map(([key, value]) => key + '=' + encodeURIComponent(value)).join('&');
    input = 'vless://' + encodeURIComponent(user.id) + '@' + encodeURIComponent(node.address) + ':' + node.port + '?' + query;
  }
  return {...parseRealityLink(input), fragment: Boolean(fragment)};
}
function parseRealitySubscription(input) {
  if (typeof input !== 'string' || input.length > 65536) throw new Error('Unsupported subscription');
  let content = input.trim();
  if (/^[A-Za-z0-9+/_=-]+$/.test(content)) {
    try {
      const binary = atob(content.replace(/-/g, '+').replace(/_/g, '/'));
      content = new TextDecoder('utf-8', {fatal: true}).decode(Uint8Array.from(binary, c => c.charCodeAt(0)));
    } catch { throw new Error('Invalid Base64 subscription'); }
  }
  if (content.length > 65536) throw new Error('Subscription is too large');
  const lines = content.split(/\r?\n/);
  if (lines.length > 256) throw new Error('Subscription has too many lines');
  const profiles = [];
  for (const [index, line] of lines.entries()) {
    const link = line.trim();
    if (!link) continue;
    if (link.length > 4096) throw new Error('Unsupported subscription line ' + (index + 1));
    let profile;
    try { profile = parseRealityLink(link); }
    catch { throw new Error('Unsupported subscription line ' + (index + 1)); }
    if (profiles.length === 32) throw new Error('Subscription has too many profiles');
    profiles.push({link, label: profile.node + ':' + profile.port});
  }
  if (!profiles.length) throw new Error('No compatible VLESS profiles');
  return profiles;
}
if (typeof module !== 'undefined') {
  module.exports = parseRealityLink;
  module.exports.parseRealityInput = parseRealityInput;
  module.exports.parseRealitySubscription = parseRealitySubscription;
}
