#!/usr/bin/env python3
"""Wire the A1-only REALITY overlay into the exact Padavan revision."""
import argparse
import hashlib
import os
from pathlib import Path
import shutil
import subprocess


def replace_once(path, anchor, replacement):
    text = path.read_text()
    if text.count(anchor) != 1:
        raise ValueError(f"{path}: expected exactly one matching integration point")
    path.write_text(text.replace(anchor, replacement))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("trunk", type=Path)
    parser.add_argument("client", type=Path)
    args = parser.parse_args()
    root = args.trunk.resolve()
    personal = os.environ.get("A1_PERSONAL_BATCH")
    if personal:
        if os.environ.get("GITHUB_ACTIONS") == "true":
            raise ValueError("private profiles must not be packaged in GitHub Actions")
        with Path(personal).open("rb") as source:
            seed = source.read(5501)
        lines = seed.split(b"\n")
        if (len(seed) > 5500 or not seed.endswith(b"\n") or b"\x00" in seed or b"\r" in seed or
                lines[0] not in (b"1", b"2", b"3", b"4", b"5") or
                len(lines) != 2 + 8 * int(lines[0])):
            raise ValueError("invalid private profile batch structure")

    integration = Path(__file__).resolve().parent
    if subprocess.check_output(["git", "rev-parse", "HEAD"], cwd=root, text=True).strip() != \
            "83cf647cfe375b3b8bf5395dbeb871e2dc1b245a":
        raise ValueError("unexpected Padavan source revision")
    if 'CONFIG_FIRMWARE_PRODUCT_ID="RT-N11P"' not in (root / ".config").read_text().splitlines():
        raise ValueError("this integration is only for RT-N11P A1")
    fingerprint = integration / "fingerprint.fpt"
    if subprocess.check_output(["git", "hash-object", fingerprint], text=True).strip() != \
            "b36797a3a1a9852aeb6be9a4e40dcaf91c498e4b":
        raise ValueError("unexpected Firefox fingerprint")

    overlay = root / ".a1-reality"
    overlay.mkdir()
    if personal:
        destination = overlay / "personal.batch"
        fd = os.open(destination, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
        with os.fdopen(fd, "wb") as target:
            target.write(seed)
    shutil.copyfile(args.client, overlay / "lc-tunnel")
    for name in ("a1-reality", "a1-health", "a1-https-init", "domains", "fingerprint.fpt", "telegram-cidrs", "direct-domains"):
        shutil.copyfile(integration / name, overlay / name)

    shutil.copyfile(integration.parent / "failover/decision.sh", overlay / "a1-failover")
    shutil.copyfile(integration / "a1-subscription.c", overlay / "a1-subscription.c")

    busybox_source = root / "configs/boards/busybox.config"
    for applet in ("CMP", "MKTEMP", "SHA256SUM", "TIMEOUT"):
        replace_once(busybox_source, f"# CONFIG_{applet} is not set", f"CONFIG_{applet}=y")

    kernel = root / "configs/boards/ASUS/RT-N11P/kernel-3.4.x.config"
    lines = kernel.read_text().splitlines()
    if kernel.is_symlink():
        kernel.unlink()
    options = dict.fromkeys((
        "EXPERIMENTAL", "NETFILTER_ADVANCED", "IP_ADVANCED_ROUTER", "IP_MULTIPLE_TABLES",
        "NETFILTER_XTABLES", "IP_NF_MANGLE", "NETFILTER_TPROXY", "NETFILTER_XT_TARGET_TPROXY",
        "NETFILTER_XT_MATCH_SOCKET", "NETFILTER_XT_TARGET_MARK", "NETFILTER_XT_TARGET_CONNMARK",
        "NETFILTER_XT_MATCH_CONNMARK", "NETFILTER_XT_MATCH_ADDRTYPE", "IP_SET", "IP_SET_HASH_IP",
        "NETFILTER_XT_SET",
    ), "y")
    options["RA_HW_NAT"] = "n"
    keys = {"CONFIG_" + key for key in options}
    lines = [line for line in lines if line.split("=", 1)[0] not in keys
             and not (line.startswith("# ") and line.split()[1] in keys)]
    lines.extend(f"CONFIG_{key}={value}" if value != "n" else f"# CONFIG_{key} is not set"
                 for key, value in options.items())
    kernel.write_text("\n".join(lines) + "\n")

    hook = "\t$(MAKEARCH) -C vendors romfs.post\n"
    files = (
        ("lc-tunnel", "usr/sbin/lc-tunnel", "0755"),
        ("a1-reality", "usr/sbin/a1-reality", "0755"),
        ("a1-failover", "usr/sbin/a1-failover", "0755"),
        ("a1-health", "usr/sbin/a1-health", "0755"),
        ("a1-https-init", "usr/sbin/a1-https-init", "0755"),
        ("fingerprint.fpt", "etc_ro/a1-reality/firefox.fpt", "0644"),
        ("domains", "etc_ro/a1-reality/domains", "0644"),
        ("telegram-cidrs", "etc_ro/a1-reality/telegram-cidrs", "0644"),
        ("direct-domains", "etc_ro/a1-reality/direct-domains", "0644"),
    )
    if personal:
        files += (("personal.batch", "etc_ro/a1-reality/personal.batch", "0600"),)
    install = "".join(f"\tinstall -D -m {mode} $(ROOTDIR)/.a1-reality/{src} $(ROMFSDIR)/{dst}\n"
                      for src, dst, mode in files)
    install += "\t$(CC) -Os -s -I$(STAGEDIR)/include $(ROOTDIR)/.a1-reality/a1-subscription.c " \
               "-L$(STAGEDIR)/lib -Wl,-rpath-link,$(STAGEDIR)/lib -lcurl -o $(ROMFSDIR)/usr/sbin/a1-subscription\n"
    # Compute once before exporting. GNU Make 4.4 otherwise expands the
    # shell command while constructing that same command's environment.
    replace_once(root / "Makefile", "FIRMWARE_MAXSIZE = ", "FIRMWARE_MAXSIZE := ")
    replace_once(root / "Makefile", hook, install + hook)

    rc = root / "user/rc"
    replace_once(rc / "rc.c", "static int\nnvram_restore_defaults(void)",
                 (integration / "migration.inc").read_text() + "\nstatic int\nnvram_restore_defaults(void)")
    replace_once(rc / "services.c", "\tstart_httpd(0);",
                 '\t(void)system("/usr/sbin/a1-https-init boot");\n\tstart_httpd(0);')
    replace_once(rc / "watchdog.c", '\t\tnvram_set_int("ntp_ready", 1);',
                 '\t\tnvram_set_int("ntp_ready", 1);\n'
                 '\t\tsystem("/usr/sbin/a1-https-init refresh &");')
    replace_once(rc / "rc.c", "\tget_eeprom_params();\n\n\tnvram_convert_misc_values();",
                 "\tget_eeprom_params();\n\n\tnvram_need_commit |= a1_v2_migrate();\n"
                 "\tnvram_convert_misc_values();")
    replace_once(rc / "rc.c", "\tstart_dns_dhcpd(is_ap_mode);",
                 '\tif (!is_ap_mode) system("/usr/sbin/a1-reality prepare");\n'
                 "\tstart_dns_dhcpd(is_ap_mode);")
    replace_once(rc / "rc.c", '\tsystem("/usr/bin/autostart.sh &");',
                 '\tif (!is_ap_mode) system("/usr/sbin/a1-reality watch &");\n'
                 '\tsystem("/usr/bin/autostart.sh &");')
    replace_once(rc / "firewall_ex.c", "\t/* enable IPv4 forward */\n\tset_ipv4_forward(1);",
                 '\tsystem("/usr/sbin/a1-reality policy");\n\n'
                 "\t/* enable IPv4 forward */\n\tset_ipv4_forward(1);")
    replace_once(rc / "services_ex.c", '\tfprintf(fp, "conf-file=%s/dnsmasq.conf\\n", storage_dir);',
                 '\tif (!is_ap_mode && system("/usr/sbin/a1-reality prepare") == 0) {\n'
                 '\t\tFILE *domains = popen("/usr/sbin/a1-reality dns-config", "r");\n'
                 '\t\tchar line[180];\n'
                 '\t\twhile (domains && fgets(line, sizeof(line), domains)) fputs(line, fp);\n'
                 '\t\tif (domains) pclose(domains);\n'
                 '\t}\n'
                 '\tfprintf(fp, "conf-file=%s/dnsmasq.conf\\n", storage_dir);')

    storage = root / "user/scripts/mtd_storage.sh"
    replace_once(storage, "\tmd5sum $tmp > $hsh\n\tbzip2 -9 $tmp 2>/dev/null",
                 "\tmd5sum $tmp > $hsh.pending\n\tbzip2 -9 $tmp 2>/dev/null")
    replace_once(storage, '\t\tif [ $? -eq 0 ]; then\n\t\t\techo "Done."',
                 '\t\tif [ $? -eq 0 ]; then\n\t\t\tmv -f $hsh.pending $hsh\n\t\t\techo "Done."')
    web = root / "user/www/n56u_ribbon_fixed"
    for src in (integration / "web").iterdir():
        shutil.copyfile(src, web / src.name)
    shutil.copyfile(integration / "reality-profile.js", web / "a1-reality-profile.js")
    replace_once(web / "vpncli.asp", '<body onload="initial();" onunload="unload_body();">',
                 '<body onload="initial();" onunload="unload_body();">\n'
                 '<p style="margin:12px"><a href="/A1_Reality.asp">VLESS REALITY</a></p>')

    httpd = root / "user/httpd/httpd.c"
    replace_once(httpd, "is_safe_ipaddr(const uaddr *ip)",
                 "is_safe_ipaddr(const uaddr *ip, int lan_only)")
    replace_once(httpd, "\t\tif (!is_safe_ifname(ife->ifa_name))",
                 "\t\tif (lan_only ? strcmp(ife->ifa_name, IFNAME_BR) != 0 : !is_safe_ifname(ife->ifa_name))")
    replace_once(httpd, "login_safe = is_safe_ipaddr(ip_now);", "login_safe = is_safe_ipaddr(ip_now, 0);")
    replace_once(httpd, "\tint len, login_state, method_id, do_logout, clen = 0;",
                 "\tint len, login_state, method_id, do_logout, clen = 0;\n\tint a1_profile_header = 0;")
    replace_once(httpd, '\t\telse if (strncasecmp( cur, "Content-Length:", 15) == 0) {',
                 '\t\telse if (strncasecmp(cur, "X-A1-Reality:", 13) == 0) {\n'
                 '\t\t\tcp = cur + 13;\n'
                 '\t\t\tcp += strspn(cp, " \\t");\n'
                 '\t\t\ta1_profile_header = strcmp(cp, "profile\\r\\n") == 0;\n'
                 '\t\t}\n'
                 '\t\telse if (strncasecmp( cur, "Content-Length:", 15) == 0) {')
    replace_once(httpd, "\t/* special case for reset browser credentials */",
                 (integration / "web-save.inc").read_text() + "\n\t/* special case for reset browser credentials */")
    print("A1 integration applied, client SHA-256:", hashlib.sha256(args.client.read_bytes()).hexdigest())


if __name__ == "__main__":
    main()
