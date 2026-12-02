	/* This endpoint has no GET action or CORS response. Browsers cannot send
	 * the custom header cross-site without a successful preflight. */
	if (strcmp(file, "a1_reality_save.cgi") == 0 || strcmp(file, "a1_reality_status.cgi") == 0 ||
	    strcmp(file, "a1_reality_diagnostics.cgi") == 0) {
		int status;
		size_t bytes;
		char profile[5500];
		FILE *pipe;

		if (method_id != HTTP_METHOD_POST || !a1_profile_header || query ||
		    login_state < 2 || !is_safe_ipaddr(&conn_ip, 1)
#if defined (SUPPORT_HTTPS)
		    || !item->ssl
#else
		    || 1
#endif
		   ) {
			send_error(403, "Forbidden", NULL, "Use HTTPS from LAN.", conn_fp);
			return;
		}
		/* Match the native Padavan HTTPS login/session path. */
#if defined (SUPPORT_HTTPS)
		http_is_ssl = item->ssl;
#endif
		if (!auth_check(authorization)) {
			http_logout(&conn_ip);
			eat_post_data(conn_fp, clen);
			send_authenticate(conn_fp);
			return;
		}
		if (login_state == 2)
			http_login(&conn_ip);
		if (strcmp(file, "a1_reality_status.cgi") == 0 || strcmp(file, "a1_reality_diagnostics.cgi") == 0) {
			if (clen != 0) {
				send_error(400, "Bad Request", NULL, "Unexpected body.", conn_fp);
				return;
			}
			pipe = popen(strcmp(file, "a1_reality_status.cgi") == 0 ?
			             "/usr/sbin/a1-reality status" : "/usr/sbin/a1-reality diagnostics", "r");
			if (!pipe) {
				send_error(500, "Internal Server Error", NULL, "Status unavailable.", conn_fp);
				return;
			}
			send_headers(200, "OK", "Cache-Control: no-store", "text/plain", NULL, conn_fp);
			while ((bytes = fread(profile, 1, sizeof(profile), pipe)) > 0) {
				if (fwrite(profile, 1, bytes, conn_fp) != bytes) break;
			}
			pclose(pipe);
			return;
		}
		if (clen < 1 || clen > (int)sizeof(profile)) {
			send_error(400, "Bad Request", NULL, "Invalid profile size.", conn_fp);
			return;
		}
		bytes = fread(profile, 1, clen, conn_fp);
		if (bytes != (size_t)clen || memchr(profile, '\0', bytes)) {
			memset(profile, 0, sizeof(profile));
			send_error(400, "Bad Request", NULL, "Invalid profile body.", conn_fp);
			return;
		}
		pipe = popen("/usr/sbin/a1-reality request", "w");
		if (!pipe) {
			memset(profile, 0, sizeof(profile));
			send_error(500, "Internal Server Error", NULL, "Could not save profile.", conn_fp);
			return;
		}
		bytes = fwrite(profile, 1, bytes, pipe);
		memset(profile, 0, sizeof(profile));
		status = pclose(pipe);
		send_headers(200, "OK", "Cache-Control: no-store", "text/plain", NULL, conn_fp);
		if (bytes != (size_t)clen || !WIFEXITED(status))
			fputs("ERROR\n", conn_fp);
		else if (WEXITSTATUS(status) == 2)
			fputs("INVALID\n", conn_fp);
		else
			fputs(status == 0 ? "OK\n" : "ERROR\n", conn_fp);
		return;
	}
