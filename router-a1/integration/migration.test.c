#include <assert.h>
#include <stdio.h>
#include <string.h>
struct entry {const char *key; char value[128];};
static struct entry store[64]; static size_t n;
static const char *nvram_safe_get(const char *k) {size_t i; for(i=0;i<n;i++) if(!strcmp(store[i].key,k)) return store[i].value; return "";}
static int nvram_set(const char *k,const char *v) {size_t i; for(i=0;i<n;i++) if(!strcmp(store[i].key,k)) break; if(i==n){store[n++].key=k;} snprintf(store[i].value,sizeof(store[i].value),"%s",v);return 0;}
#include "migration.inc"
static void eq(const char *k,const char *v) {assert(!strcmp(nvram_safe_get(k),v));}
int main(void) {
 FILE *installer = fopen("router-a1/integration/install_padavan.py", "r");
 char script[16384]; size_t len;
 assert(installer);
 len = fread(script, 1, sizeof(script)-1, installer);
 assert(!ferror(installer) && feof(installer)); fclose(installer);
 script[len] = '\0';
 /* Defaults may already be scheduled for commit; migration must still run. */
 assert(strstr(script, "nvram_need_commit |= a1_v2_migrate();"));
 nvram_set("rt_wpa_psk","synthetic-test-key"); nvram_set("http_passwd","synthetic-admin-key"); nvram_set("rt_auth_mode","psk"); nvram_set("rt_ssid","old"); nvram_set("rt_channel","6"); nvram_set("lan_ipaddr","192.168.9.1"); nvram_set("dhcp_staticlist","fixture"); nvram_set("wan_proto","pppoe"); nvram_set("http_proto","2");
 assert(a1_v2_migrate()==1); eq("rt_ssid","Asus"); eq("rt_wpa_psk","synthetic-test-key"); eq("http_passwd","synthetic-admin-key"); eq("http_username","admin"); eq("rt_gmode","2"); eq("rt_HT_BW","0"); eq("rt_wpa_mode","2"); eq("rt_crypto","aes"); eq("rt_guest_enable","0"); eq("http_access","2"); eq("misc_http_x","0"); eq("https_wopen","0"); eq("preferred_lang","RU"); eq("rt_channel","6"); eq("lan_ipaddr","192.168.9.1"); eq("dhcp_staticlist","fixture"); eq("wan_proto","pppoe"); eq("http_proto","2");
 nvram_set("rt_ssid","user-edited"); assert(a1_v2_migrate()==0); eq("rt_ssid","user-edited");
 n=0; nvram_set("rt_ssid","existing-open"); nvram_set("rt_auth_mode","open"); nvram_set("rt_wpa_psk","short"); assert(a1_v2_migrate()==1); eq("rt_ssid","existing-open"); eq("rt_auth_mode","open"); eq("rt_wpa_psk","short"); eq("http_username",""); assert(a1_v2_migrate()==0);
 n=0; nvram_set("rt_wpa_psk","abcdefgh"); nvram_set("rt_auth_mode","open"); nvram_set("rt_ssid","existing-open"); assert(a1_v2_migrate()==1); eq("rt_ssid","existing-open"); eq("rt_auth_mode","open");
 puts("A1 migration regression passed"); return 0;
}
