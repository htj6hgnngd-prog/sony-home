# RT-N11P A1 — build candidate, not approved for flashing

Target ASUS RT-N11P A1, MT7620N, 580 MHz, 32 MiB RAM, 8 MiB flash. Do not use on B1. Dedicated branch, no changes to Flower Glass branches.

Pinned upstream: https://github.com/OpenPadavan/padavan/commit/83cf647cfe375b3b8bf5395dbeb871e2dc1b245a
Board profile: trunk/configs/templates/asus/rt-n11p.config
Partition definition: trunk/configs/boards/ASUS/RT-N11P/partitions.config. Firmware max 0x770000 bytes.
Goal: AmneziaWG/WireGuard with IPSet policy routing, ZRAM, 2.7 Wi-Fi driver, Dropbear, no overclock. No user secrets. 
Source-confirmed upstream includes VPN client scripts, watchdog, and IPSet control. Actual build, connection to a VPN provider, full-system RAM, policy routing, hardware and recovery tests remain pending.
Stock recovery: https://dlcdnets.asus.com/pub/ASUS/wireless/RT-N11P/FW_RT_N11P_30043807378.ZIP
Stock TRX SHA256 f671b99f7a43e5408dfe8bd78ff1a372501ce98554836870b735eacc83d4b6ff.
ASUS recovery requires wired LAN; iPhone Wi-Fi alone does not provide confirmed recovery. Never flash until recovery is arranged and firmware is verified. Do not flash a bootloader or Factory partition.
Next: build candidate and inspect image, test on appropriate hardware, then use a test AWG profile matching the built implementation.
