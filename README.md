# S5W2C

[简体中文](README.zh-CN.md)

S5W2C is a **SOCKS5 proxy server for Android**. Devices on your local network connect to it over **Wi-Fi**, and it forwards their traffic over **mobile data**.

The proxy runs in the background and can be toggled from Quick Settings or a home screen widget.

<p align="center">
  <img src="img/procedure.png" alt="Network routing diagram" width="480">
</p>

<p align="center">
  <img src="img/Screenshot_en.png" alt="S5W2C app screenshot" width="320">
</p>

## Use Case
Some destination addresses or network protocols are forbidden when using WiFi or Ethernet, but available when using mobile data. S5W2C can be used to bypass these limitations in such cases.

## Limitations
1. S5W2C does not support IPv6 target addresses and Bind requests.
2. Tun2socks is not implemented in S5W2C to handle requests from other applications on the device itself. An alternative solution is to use V2rayNG as a Socks5 client.
