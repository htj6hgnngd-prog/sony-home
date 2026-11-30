	/* This endpoint has no GET action or CORS response. Browsers cannot send
	 * the custom header cross-site without a successful preflight. */
	if (strcmp(file, "a1_reality_save.cgi") == 0) {
		int status;
		size_t bytes;
		char profile[1024];
		FILE *writer;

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
		if (!auth_check(authorization)) {
			eat_post_data(conn_fp, clen);
			send_authenticate(conn_fp);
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
		writer = popen("/usr/sbin/a1-reality save", "w");
		if (!writer) {
			memset(profile, 0, sizeof(profile));
			send_error(500, "Internal Server Error", NULL, "Could not save profile.", conn_fp);
			return;
		}
		bytes = fwrite(profile, 1, bytes, writer);
		memset(profile, 0, sizeof(profile));
		status = pclose(writer);
		if (bytes != (size_t)clen || status != 0) {
			send_error(400, "Bad Request", NULL, "Profile could not be activated.", conn_fp);
			return;
		}
		send_headers(200, "OK", "Cache-Control: no-store", "text/plain", NULL, conn_fp);
		fputs("OK\n", conn_fp);
		return;
	}
