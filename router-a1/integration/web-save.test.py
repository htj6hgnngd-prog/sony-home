"""Test verb, HTTPS, LAN and authentication checks on the actual C endpoint."""
from pathlib import Path
import subprocess
import tempfile

fragment = (Path(__file__).resolve().parent / "web-save.inc").read_text()
harness = r"""
#define _GNU_SOURCE
#include <stdlib.h>
#include <stdio.h>
#include <string.h>
#include <sys/wait.h>

#define SUPPORT_HTTPS 1
#define HTTP_METHOD_POST 1

struct session { int ssl; };
static int response, http_is_ssl, logged_in, logged_out;
static void http_login(const int *ip) { (void)ip; ++logged_in; }
static void http_logout(const int *ip) { (void)ip; ++logged_out; }
static int is_safe_ipaddr(const int *ip, int lan) { return *ip && lan; }
static int auth_check(const char *authorization) { return authorization != NULL && http_is_ssl; }
static void eat_post_data(FILE *f, int n) { (void)f; (void)n; }
static void send_error(int code,const char *label,const char *header,const char *msg,FILE *f)
{ (void)label;(void)header;(void)msg;(void)f;response = code; }
static void send_authenticate(FILE *f) { (void)f;response = 401; }
static void send_headers(int code,const char *label,const char *header,const char *mime,void *st,FILE *f)
{ (void)label;(void)header;(void)mime;(void)st;(void)f;response = code; }
static FILE *launch(const char *mode) {
    if (*mode != 'r') abort();
    static char data[] = "0 idle\n";
    return fmemopen(data, strlen(data), "r");
}
#define popen(command,mode) launch(mode)
#define pclose(stream) fclose(stream)
static void route(const char *file, int method_id, int a1_profile_header, const char *query, int login_state,
           int conn_ip, const struct session *item, const char *authorization, int clen, FILE *conn_fp) {
"""
tail = r"""
}
static void verify(int verb, int header, const char *query, int session, int lan,
                   int tls, const char *auth, int length, int expected) {
    struct session conn = {tls};
    FILE *stream = tmpfile();
    if (!stream) abort();
    response = http_is_ssl = logged_in = logged_out = 0;
    route("a1_reality_status.cgi", verb, header, query, session, lan, &conn, auth, length, stream);
    if (response != expected) abort();
    if (expected == 401 && logged_out != 1) abort();
    if (session == 2 && expected == 200 && logged_in != 1) abort();
    if (expected == 403 && (logged_in || logged_out)) abort();
    if (response == 200) {
        char status[16];
        rewind(stream);
        if (!fgets(status, sizeof(status), stream) || strcmp(status, "0 idle\n")) abort();
    }
    fclose(stream);
}
int main(void) {
    struct session conn = {1};
    FILE *diagnostic_stream = tmpfile();
    if (!diagnostic_stream) abort();
    response = 0;
    route("a1_reality_diagnostics.cgi",1,1,NULL,3,1,&conn,"token",0,diagnostic_stream);
    if (response != 200) abort();
    conn.ssl = 0;
    response = 0;
    route("a1_reality_diagnostics.cgi",1,1,NULL,3,1,&conn,"token",0,diagnostic_stream);
    if (response != 403) abort();
    fclose(diagnostic_stream);
    verify(1,1,NULL,3,1,1,"token",0,200);
    verify(1,1,NULL,2,1,1,"token",0,200);
    verify(0,1,NULL,3,1,1,"token",0,403);
    verify(1,0,NULL,3,1,1,"token",0,403);
    verify(1,1,"x",3,1,1,"token",0,403);
    verify(1,1,NULL,1,1,1,"token",0,403);
    verify(1,1,NULL,3,0,1,"token",0,403);
    verify(1,1,NULL,3,1,0,"token",0,403);
    verify(1,1,NULL,3,1,1,NULL,0,401);
    verify(1,1,NULL,3,1,1,"token",17,400);
}
"""
with tempfile.TemporaryDirectory() as work:
    source = Path(work) / "handler.c"
    binary = Path(work) / "handler"
    source.write_text(harness + fragment + tail)
    subprocess.run(["cc", "-std=gnu99", "-Wall", "-Wextra", "-Werror", str(source), "-o", str(binary)], check=True)
    subprocess.run([binary], check=True)

print("10 HTTPS endpoint guard cases passed")
