/* Bounded native VLESS list parser and authenticated HTTPS subscription fetch.
 * No URL or profile secrets are ever printed to stderr or passed in argv.
 * Only the subset accepted by the pinned REALITY client is imported.
 */
#define _POSIX_C_SOURCE 200809L
#include <arpa/inet.h>
#include <ctype.h>
#include <curl/curl.h>
#include <netdb.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <strings.h>

#define MAX_BODY 65536u
#define MAX_URL 2048u
#define MAX_RECORD 1024u
#define MAX_SLOTS 5
#define MAX_LINES 256
#define CA_FILE "/etc_ro/ca-certificates.crt"

struct record { char text[MAX_RECORD + 1]; };
struct urlparts { char host[254], port[6]; };

static char *read_input(size_t limit, size_t *length)
{
    char *buf = malloc(limit + 1);
    size_t n;
    if (!buf) return NULL;
    n = fread(buf, 1, limit + 1, stdin);
    if (ferror(stdin) || n > limit || memchr(buf, 0, n)) {
        free(buf); return NULL;
    }
    buf[n] = 0;
    *length = n;
    return buf;
}

static char *trim(char *s)
{
    char *end;
    while (*s && isspace((unsigned char)*s)) ++s;
    end = s + strlen(s);
    while (end > s && isspace((unsigned char)end[-1])) --end;
    *end = 0;
    return s;
}

static int hexval(unsigned char c)
{
    if (c >= '0' && c <= '9') return c - '0';
    if (c >= 'a' && c <= 'f') return c - 'a' + 10;
    if (c >= 'A' && c <= 'F') return c - 'A' + 10;
    return -1;
}

static int decode(const char *s, char *out, size_t capacity)
{
    size_t n = 0;
    while (*s) {
        unsigned char c = (unsigned char)*s++;
        if (c == '%') {
            int a, b;
            if (!s[0] || !s[1] || (a=hexval((unsigned char)s[0])) < 0 ||
                (b=hexval((unsigned char)s[1])) < 0) return 0;
            c = (unsigned char)((a << 4) | b);
            s += 2;
        }
        if (c < 32 || c >= 127 || n + 1 >= capacity) return 0;
        out[n++] = (char)c;
    }
    out[n] = 0;
    return 1;
}

static void lower(char *s)
{
    for (; *s; ++s) *s = (char)tolower((unsigned char)*s);
}

static int host_ok(const char *s)
{
    size_t label = 0, n = strlen(s);
    const char *p;
    int numeric = 1;
    struct in_addr ip;
    if (!n || n > 253) return 0;
    for (p=s; *p; ++p) {
        unsigned char c = (unsigned char)*p;
        if (!(isdigit(c) || c == '.')) numeric = 0;
        if (c == '.') {
            if (!label || p[-1] == '-') return 0;
            label = 0;
        } else {
            if (!(isalnum(c) || c == '-') || (!label && c == '-') || ++label > 63)
                return 0;
        }
    }
    if (!label || p[-1] == '-') return 0;
    return !numeric || inet_pton(AF_INET, s, &ip) == 1;
}

static int port_ok(const char *s)
{
    size_t n = strlen(s);
    long v;
    if (!n || n > 5 || strspn(s, "0123456789") != n) return 0;
    v = strtol(s, NULL, 10);
    return v >= 1 && v <= 65535;
}

static int uuid_ok(const char *s)
{
    size_t i;
    if (strlen(s) != 36) return 0;
    for (i=0; i<36; ++i) {
        if (i==8 || i==13 || i==18 || i==23) {
            if (s[i]!='-') return 0;
        } else if (hexval((unsigned char)s[i])<0) return 0;
    }
    return 1;
}

static int ishex(const char *s)
{
    for (; *s; ++s) if (hexval((unsigned char)*s) < 0) return 0;
    return 1;
}

static int key_ok(const char *s)
{
    size_t n = strlen(s);
    if (n == 64) return ishex(s);
    return n == 43 &&
        strspn(s, "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789_-") == n &&
        strchr("AEIMQUYcgkosw048", s[42]) != NULL;
}

enum { SECURITY, TYPE, SNI, PBK, SID, FP, FLOW, ENCRYPTION, HEADER, SPX, KEYCOUNT };
static const char *const keys[KEYCOUNT] = {
    "security", "type", "sni", "pbk", "sid", "fp", "flow", "encryption", "headerType", "spx"
};

static int parse_link(char *link, struct record *record)
{
    char uuid[37], host[254], port[6], val[KEYCOUNT][256] = {{0}};
    unsigned seen = 0;
    char *authority, *query, *at, *colon, *fragment, *part, *next;
    const char *flow;
    int i, n;
    size_t len = strlen(link);
    if (len > 4096 || strncasecmp(link, "vless://", 8)) return 0;
    authority = link + 8;
    fragment = strchr(authority, '#');
    if (fragment) *fragment = 0;
    query = strchr(authority, '?');
    if (!query) return 0;
    *query++ = 0;
    at = strchr(authority, '@');
    if (!at) return 0;
    *at++ = 0;
    colon = strchr(at, ':');
    if (!colon) return 0;
    *colon++ = 0;
    if (!decode(authority, uuid, sizeof(uuid)) || !uuid_ok(uuid) ||
        !decode(at, host, sizeof(host)) || !host_ok(host) ||
        !decode(colon, port, sizeof(port)) || !port_ok(port)) return 0;
    lower(uuid); lower(host);
    for (part=query; part; part=next) {
        char key[32], *eq;
        next = strchr(part, '&');
        if (next) *next++ = 0;
        eq = strchr(part, '=');
        if (!eq) return 0;
        *eq++ = 0;
        if (!decode(part, key, sizeof(key))) return 0;
        for (i=0; i<KEYCOUNT && strcmp(key, keys[i]); ++i) {}
        if (i==KEYCOUNT || (seen & (1u<<i)) ||
            !decode(eq, val[i], sizeof(val[i]))) return 0;
        seen |= 1u<<i;
    }
    if (strcmp(val[SECURITY],"reality") ||
        (strcmp(val[TYPE],"raw") && strcmp(val[TYPE],"tcp")) ||
        !host_ok(val[SNI]) || strcmp(val[FP],"firefox") ||
        !key_ok(val[PBK]) || strlen(val[SID])>16 || strlen(val[SID])%2 ||
        !ishex(val[SID])) return 0;
    if ((seen&(1u<<ENCRYPTION)) && strcmp(val[ENCRYPTION],"none")) return 0;
    if ((seen&(1u<<HEADER)) && strcmp(val[HEADER],"none")) return 0;
    if (val[SPX][0]) return 0;
    flow = val[FLOW][0] ? val[FLOW] : "none";
    if (strcmp(flow,"none") && strcmp(flow,"xtls-rprx-vision") &&
        strcmp(flow,"xtls-rprx-vision-udp443")) return 0;
    lower(val[SNI]); lower(val[SID]);
    if (strlen(val[PBK])==64) lower(val[PBK]);
    n = snprintf(record->text, sizeof(record->text), "%s\n%ld\n%s\n%s\n%s\n%s\n0\n%s\n",
                 host, strtol(port,NULL,10), val[SNI], val[PBK], val[SID], flow, uuid);
    return n>0 && (size_t)n<sizeof(record->text);
}

static int b64value(unsigned char c)
{
    if (c>='A' && c<='Z') return c-'A';
    if (c>='a' && c<='z') return c-'a'+26;
    if (c>='0' && c<='9') return c-'0'+52;
    if (c=='+' || c=='-') return 62;
    if (c=='/' || c=='_') return 63;
    return -1;
}

static int decode_b64(char *s)
{
    size_t r, w=0, chars=0, pad=0;
    unsigned bits=0;
    uint32_t acc=0;
    for (r=0; s[r]; ++r) {
        int v;
        unsigned char c=(unsigned char)s[r];
        if (isspace(c)) continue;
        if (c=='=') { if (++pad>2) return 0; continue; }
        if (pad || (v=b64value(c))<0) return 0;
        ++chars;
        acc=(acc<<6)|(unsigned)v;
        bits+=6;
        if (bits>=8) {
            bits-=8;
            s[w++]=(char)((acc>>bits)&255);
        }
    }
    if (chars%4==1 || (pad && (chars+pad)%4) ||
        (bits && (acc & ((1u<<bits)-1))) || memchr(s,0,w)) return 0;
    s[w]=0;
    return 1;
}

static int parse_list(char *input)
{
    struct record records[MAX_SLOTS], temp;
    size_t count=0, lines=0, i;
    char *line, *save=NULL, *s=trim(input);
    if (!strstr(s,"://") && !decode_b64(s)) return 2;
    for (line=strtok_r(s,"\n",&save); line;
         line=strtok_r(NULL,"\n",&save)) {
        if (++lines>MAX_LINES || !parse_link(trim(line), &temp)) return 2;
        for (i=0; i<count && strcmp(records[i].text,temp.text); ++i) {}
        if (i==count) {
            if (count==MAX_SLOTS) return 2;
            records[count++]=temp;
        }
    }
    if (!count) return 2;
    if (printf("batch 0\n%u\n",(unsigned)count)<0) return 1;
    for (i=0; i<count; ++i) if (fputs(records[i].text,stdout)==EOF) return 1;
    return fflush(stdout)==0 ? 0 : 1;
}

static int public_ipv4(struct in_addr ip)
{
    uint32_t a=ntohl(ip.s_addr);
    unsigned first=a>>24;
    if (first==0 || first==10 || first==127 || first>=224) return 0;
    if ((a>>22)==0x191 || (a>>16)==0xa9fe || (a>>20)==0xac1 ||
        (a>>16)==0xc0a8 || ((a>>24)==192 && ((a>>8)==0xc00000 || (a>>8)==0xc00002 ||
        (a>>8)==0xc05863)) || (a>>17)==0x6309 ||
        (a>>8)==0xc63364 || (a>>8)==0xcb0071) return 0;
    return 1;
}

static int url_ok(const char *url, struct urlparts *parts)
{
    CURLU *u=NULL;
    char *scheme=NULL, *host=NULL, *port=NULL, *tmp=NULL;
    int ok=0;
    struct in_addr ip;
    const unsigned char *p=(const unsigned char*)url;
    size_t n;
    for (; *p; ++p) if (*p<=32 || *p>=127) return 0;
    if (strncmp(url,"https://",8)) return 0;
    u=curl_url();
    if (!u || curl_url_set(u,CURLUPART_URL,url,0) ||
        curl_url_get(u,CURLUPART_SCHEME,&scheme,0) || strcmp(scheme,"https") ||
        curl_url_get(u,CURLUPART_HOST,&host,0) || !host_ok(host) ||
        curl_url_get(u,CURLUPART_PORT,&port,CURLU_DEFAULT_PORT) || !port_ok(port)) goto done;
    if (!curl_url_get(u,CURLUPART_USER,&tmp,0)) goto done;
    if (!curl_url_get(u,CURLUPART_PASSWORD,&tmp,0)) goto done;
    if (!curl_url_get(u,CURLUPART_FRAGMENT,&tmp,0)) goto done;
    n=strlen(host);
    if (!strcasecmp(host,"localhost") || (n>10 && !strcasecmp(host+n-10,".localhost"))) goto done;
    if (inet_pton(AF_INET,host,&ip)==1 && !public_ipv4(ip)) goto done;
    memcpy(parts->host,host,n+1);
    memcpy(parts->port,port,strlen(port)+1);
    ok=1;
done:
    curl_free(scheme); curl_free(host); curl_free(port); curl_free(tmp);
    curl_url_cleanup(u);
    return ok;
}

struct response { char data[MAX_BODY]; size_t length; };
static size_t receive(char *ptr, size_t size, size_t nmemb, void *arg)
{
    struct response *r=arg;
    size_t n;
    if (size && nmemb>SIZE_MAX/size) return 0;
    n=size*nmemb;
    if (n>MAX_BODY-r->length) return 0;
    memcpy(r->data+r->length,ptr,n);
    r->length+=n;
    return n;
}

static int fetch_url(const char *url, const struct urlparts *parts)
{
    struct addrinfo hints={0}, *addresses=NULL, *a;
    struct response *response=NULL;
    struct curl_slist *resolve=NULL;
    char ip[INET_ADDRSTRLEN], entry[280];
    CURL *curl=NULL;
    long status=0;
    int result=1;
    hints.ai_family=AF_INET;
    hints.ai_socktype=SOCK_STREAM;
    if (getaddrinfo(parts->host,parts->port,&hints,&addresses)) return 1;
    ip[0]=0;
    for (a=addresses; a; a=a->ai_next) {
        struct sockaddr_in *v4=(struct sockaddr_in*)a->ai_addr;
        if (a->ai_family==AF_INET && a->ai_addrlen>=sizeof(*v4) &&
            public_ipv4(v4->sin_addr) && inet_ntop(AF_INET,&v4->sin_addr,ip,sizeof(ip))) break;
    }
    freeaddrinfo(addresses);
    if (!ip[0]) return 2;
    if (snprintf(entry,sizeof(entry),"%s:%s:%s",parts->host,parts->port,ip)>=(int)sizeof(entry)) return 2;
    resolve=curl_slist_append(NULL,entry);
    response=calloc(1,sizeof(*response));
    curl=curl_easy_init();
    if (!resolve || !response || !curl) goto done;
#define SET(k,v) do { if (curl_easy_setopt(curl,(k),(v))!=CURLE_OK) goto done; } while(0)
    SET(CURLOPT_URL,url);
    SET(CURLOPT_RESOLVE,resolve);
    SET(CURLOPT_IPRESOLVE,(long)CURL_IPRESOLVE_V4);
    SET(CURLOPT_PROXY,"");
    SET(CURLOPT_NOPROXY,"*");
    SET(CURLOPT_FOLLOWLOCATION,0L);
#if LIBCURL_VERSION_NUM >= 0x075500
    SET(CURLOPT_PROTOCOLS_STR,"https");
#else
    SET(CURLOPT_PROTOCOLS,(long)CURLPROTO_HTTPS);
#endif
    SET(CURLOPT_SSL_VERIFYPEER,1L);
    SET(CURLOPT_SSL_VERIFYHOST,2L);
    SET(CURLOPT_CAINFO,CA_FILE);
    SET(CURLOPT_NOSIGNAL,1L);
    SET(CURLOPT_CONNECTTIMEOUT,5L);
    SET(CURLOPT_TIMEOUT,12L);
    SET(CURLOPT_MAXFILESIZE_LARGE,(curl_off_t)MAX_BODY);
    SET(CURLOPT_USERAGENT,"Padavan-A1/2");
    SET(CURLOPT_WRITEFUNCTION,receive);
    SET(CURLOPT_WRITEDATA,response);
    if (curl_easy_perform(curl)!=CURLE_OK ||
        curl_easy_getinfo(curl,CURLINFO_RESPONSE_CODE,&status)!=CURLE_OK ||
        status!=200 || !response->length) goto done;
    if (fwrite(response->data,1,response->length,stdout)==response->length && !fflush(stdout))
        result=0;
done:
    if (curl) curl_easy_cleanup(curl);
    curl_slist_free_all(resolve);
    free(response);
    return result;
#undef SET
}

int main(int argc, char **argv)
{
    char *input;
    size_t length;
    int result=2;
    struct urlparts parts;
    if (argc!=2) return 2;
    if (!strcmp(argv[1],"parse")) {
        input=read_input(MAX_BODY,&length);
        if (!input) return 2;
        result=parse_list(input);
        free(input);
        return result;
    }
    if (strcmp(argv[1],"validate-url") && strcmp(argv[1],"fetch")) return 2;
    input=read_input(MAX_URL,&length);
    if (!input) return 2;
    if (curl_global_init(CURL_GLOBAL_DEFAULT)==CURLE_OK) {
        char *url=trim(input);
        if (url_ok(url,&parts))
            result=!strcmp(argv[1],"fetch") ? fetch_url(url,&parts) : 0;
        curl_global_cleanup();
    }
    free(input);
    return result;
}
