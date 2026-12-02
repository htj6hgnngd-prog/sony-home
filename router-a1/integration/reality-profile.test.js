'use strict';
const assert=require('node:assert/strict');
const parse=require('./reality-profile.js');
const tests=[
  [
    "vless://11111111-2222-4333-8444-555555555555@example.net:443?security=reality&type=tcp&sni=example.org&pbk=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA&fp=firefox&sid=0123abcd#Test",
    true
  ],
  [
    "vless://11111111-2222-4333-8444-555555555555@example.net:443?security=reality&type=raw&sni=example.org&pbk=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA&fp=firefox&sid=0123abcd#Test",
    true
  ],
  [
    "vless://11111111-2222-4333-8444-555555555555@example.net:443?security=reality&type=tcp&sni=example.org&pbk=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA&fp=firefox#Test",
    true
  ],
  [
    "vless://11111111-2222-4333-8444-555555555555@example.net:443?security=reality&type=tcp&sni=example.org&pbk=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA&fp=firefox&sid=0123abcd&flow=xtls-rprx-vision#Test",
    true
  ],
  [
    "vless://11111111-2222-4333-8444-555555555555@example.net:443?security=reality&type=tcp&sni=example.org&pbk=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA&fp=firefox&sid=0123abcd&encryption=none&headerType=none#Test",
    true
  ],
  [
    "vless://11111111-2222-4333-8444-555555555555@example.net:443?security=tls&type=tcp&sni=example.org&pbk=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA&fp=firefox&sid=0123abcd#Test",
    false
  ],
  [
    "vless://11111111-2222-4333-8444-555555555555@example.net:443?security=reality&type=xhttp&sni=example.org&pbk=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA&fp=firefox&sid=0123abcd#Test",
    false
  ],
  [
    "vless://11111111-2222-4333-8444-555555555555@example.net:443?security=reality&type=tcp&sni=example.org&pbk=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA&fp=chrome&sid=0123abcd#Test",
    false
  ],
  [
    "vless://11111111-2222-4333-8444-555555555555@example.net:443?security=reality&type=tcp&sni=example.org&pbk=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA&fp=firefox&sid=abc#Test",
    false
  ],
  [
    "vless://11111111-2222-4333-8444-555555555555@example.net:65536?security=reality&type=tcp&sni=example.org&pbk=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA&fp=firefox&sid=0123abcd#Test",
    false
  ],
  [
    "vless://11111111-2222-4333-8444-555555555555@example.net:443?security=reality&type=tcp&sni=%0Afoo&pbk=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA&fp=firefox&sid=0123abcd#Test",
    false
  ],
  [
    "vless://11111111-2222-4333-8444-555555555555@example.net:443?security=reality&type=tcp&sni=example.org&pbk=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA&fp=firefox&sid=0123abcd&sni=evil.example#Test",
    false
  ],
  [
    "vless://11111111-2222-4333-8444-555555555555@example.net:443?security=reality&type=tcp&sni=example.org&pbk=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA&fp=firefox&sid=0123abcd&flow=bad#Test",
    false
  ],
  [
    "vless://11111111-2222-4333-8444-555555555555@example.net:443?security=reality&type=tcp&sni=example.org&pbk=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA&fp=firefox&sid=0123abcd&finalmask=foo#Test",
    false
  ],
  [
    "vless://notauuid-2222-4333-8444-555555555555@example.net:443?security=reality&type=tcp&sni=example.org&pbk=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA&fp=firefox&sid=0123abcd#Test",
    false
  ],
  [
    "vless://11111111-2222-4333-8444-555555555555@example.net:443?security=reality&type=tcp&sni=example.org&pbk=x&fp=firefox&sid=0123abcd#Test",
    false
  ],
  [
    "vless://11111111-2222-4333-8444-555555555555@example.net:443?security=reality&type=tcp&sni=example.org&pbk=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA&fp=firefox&sid=0123abcd&spx=%2Fsecret#Test",
    false
  ],
  [
    "vless://11111111-2222-4333-8444-555555555555@example.net:443?security=reality&type=tcp&sni=example.org&pbk=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA&fp=firefox&sid=0123abcd&sni=%ZZ#Test",
    false
  ],
  [
    "vless://11111111-2222-4333-8444-555555555555@example..net:443?security=reality&type=tcp&sni=example.org&pbk=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA&fp=firefox&sid=0123abcd#Test",
    false
  ],
  [
    "vless://11111111-2222-4333-8444-555555555555@192.168.0.999:443?security=reality&type=tcp&sni=example.org&pbk=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA&fp=firefox&sid=0123abcd#Test",
    false
  ],
  [
    "vless://11111111-2222-4333-8444-555555555555@example.net:443?security=reality&type=tcp&sni=example.org&pbk=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA&fp=firefox&sid=0123abcd&foo=bar#Test",
    false
  ]
];
for(const [s,ok] of tests){if(ok)assert.doesNotThrow(()=>parse(s));else assert.throws(()=>parse(s));}
const v=parse(tests[0][0]);assert.equal(v.flow,'none');assert.equal(v.port,443);assert.equal(v.short_id,'0123abcd');assert.equal(v.node,'example.net');
console.log('22 parser checks passed');

const sample = {outbounds: [{protocol: 'vless', settings: {vnext: [{
  address: 'example.net', port: 443, users: [{id: '11111111-2222-4333-8444-555555555555', flow: '', encryption: 'none'}]
}]}, streamSettings: {network: 'tcp', security: 'reality', realitySettings: {
  fingerprint: 'firefox', publicKey: 'AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA',
  serverName: '192.0.2.2', shortId: '0123abcd'
}, tcpSettings: {}, finalmask: {tcp: [{type: 'fragment', settings: {
  delays: ['0'], lengths: ['10-20'], packets: 'tlshello'
}}]}}}]};
const parseInput = parse.parseRealityInput;
assert.equal(parseInput(JSON.stringify(sample)).fragment, true);
assert.equal(parseInput(JSON.stringify(sample)).sni, '192.0.2.2');
assert.equal(parseInput(tests[0][0], true).fragment, true);
const stream = sample.outbounds[0].streamSettings;
stream.finalmask.tcp[0].settings.lengths = ['11-20'];
assert.throws(() => parseInput(JSON.stringify(sample)));
delete stream.finalmask;
assert.equal(parseInput(JSON.stringify(sample), true).fragment, false);
console.log('5 Happ and FinalMask checks passed');

const parseSubscription = parse.parseRealitySubscription;
const links = [tests[0][0], tests[1][0]].join('\r\n');
assert.equal(parseSubscription(links).length, 2);
assert.equal(parseSubscription(Buffer.from(links).toString('base64url'))[0].link, tests[0][0]);
assert.throws(() => parseSubscription('ss://example.test\n' + tests[0][0]), /line 1/i);
assert.throws(() => parseSubscription(tests[0][0] + '\n' + tests[6][0]), /line 2/i);
assert.throws(() => parseSubscription(tests[0][0] + '\n' + 'x'.repeat(4097)), /line 2/i);
assert.throws(() => parseSubscription(Array(257).fill(tests[0][0]).join('\n')));
assert.throws(() => parseSubscription(Array(33).fill(tests[0][0]).join('\n')));
assert.throws(() => parseSubscription('hysteria2://example.test'));
assert.throws(() => parseSubscription('a'.repeat(65537)));
console.log('5 subscription checks passed');
