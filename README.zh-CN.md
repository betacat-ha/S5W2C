# S5W2C

[English](README.md)

S5W2C 是一款 Android **SOCKS5 代理服务器**。局域网设备通过 **Wi-Fi** 连接代理，流量由手机的**移动数据网络**转发。

代理可在后台运行，也可通过快捷设置磁贴或桌面小组件开启或关闭。

<p align="center">
  <img src="img/procedure.png" alt="网络转发示意图" width="480">
</p>

<p align="center">
  <img src="img/Screenshot_zh-cn.png" alt="S5W2C 应用截图" width="320">
</p>

## 使用场景

某些目标地址或网络协议在 Wi-Fi 或以太网上受限，但通过移动数据网络可以使用。此时，局域网设备可以通过 S5W2C 使用手机的移动数据访问这些目标。

## 限制

1. S5W2C 暂不支持 IPv6 目标地址和 SOCKS5 `BIND` 请求。
2. S5W2C 未内置 Tun2socks，无法通过这种方式接管本机其他应用的请求。可以使用 v2rayNG 作为 SOCKS5 客户端。
