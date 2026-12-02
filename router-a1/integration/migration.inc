/* A1 V2: migrate an existing configuration, never ship secrets. */
static int a1_valid_psk(const char *p)
{
	size_t i, n = strlen(p);
	if (n < 8 || n > 64) return 0;
	for (i = 0; i < n; ++i) {
		unsigned char c = (unsigned char)p[i];
		if (n == 64) {
			if (!((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F'))) return 0;
		} else if (c < 32 || c > 126) return 0;
	}
	return 1;
}

static int a1_v2_migrate(void)
{
	static const struct { const char *key, *value; } common[] = {
		{"http_access", "2"}, {"misc_http_x", "0"}, {"https_wopen", "0"},
		{"preferred_lang", "RU"}
	};
	static const struct { const char *key, *value; } wireless[] = {
		{"rt_ssid", "Asus"}, {"rt_gmode", "2"}, {"rt_HT_BW", "0"},
		{"rt_wpa_mode", "2"}, {"rt_crypto", "aes"}, {"rt_wep_x", "0"},
		{"rt_pmf", "0"}, {"rt_pmfsha256", "0"}, {"rt_wme", "1"},
		{"rt_closed", "0"}, {"rt_guest_enable", "0"}
	};
	size_t i;
	int ok = 1;
	if (!strcmp(nvram_safe_get("a1_v2_migrated"), "1")) return 0;
	for (i = 0; i < sizeof(common)/sizeof(common[0]); ++i)
		if (nvram_set(common[i].key, common[i].value) != 0) ok = 0;
	/* Preserve both passwords and avoid switching open/enterprise/WEP networks. */
	if (strlen(nvram_safe_get("http_passwd")) && nvram_set("http_username", "admin") != 0) ok = 0;
	if (!strcmp(nvram_safe_get("rt_auth_mode"), "psk") && a1_valid_psk(nvram_safe_get("rt_wpa_psk"))) {
		for (i = 0; i < sizeof(wireless)/sizeof(wireless[0]); ++i)
			if (nvram_set(wireless[i].key, wireless[i].value) != 0) ok = 0;
	}
	if (!ok || nvram_set("a1_v2_migrated", "1") != 0) return 0;
	return 1;
}
