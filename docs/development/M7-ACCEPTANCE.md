# M7 验收记录 — 现货交易前端接真接口

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-15 |
| 前端 | `frontend/exchange-web`（Vite + React + Ant Design） |
| 后端 | exchange-core `:18091`、matching-core `:18092` |
| 代理 | Vite `/api`、`/ws` → `127.0.0.1:18091` |

## 已交付

| 能力 | 说明 |
|------|------|
| 登录/注册 | JWT 写入 localStorage，hydrate `/auth/me` |
| 模拟充值 | `POST /wallet/deposits/simulate` + 幂等键 |
| 下单/撤单 | LIMIT GTC → `/order`、`DELETE /order/{id}` |
| 余额 / 委托 / 我的成交 | 轮询真接口 |
| 行情 | ticker / depth / public trades REST |
| WS | `/ws/v1/market` SUBSCRIBE trade+ticker，失效 Query 缓存 |
| i18n | en-US / zh-CN / zh-TW |

## 已验证（真实执行）

| 用例 | 结果 |
|------|------|
| `npm run build`（tsc + vite） | PASS |
| `npm run dev` + Vite 代理 `/api` → core | PASS（`localhost:5173`） |
| 后端 health core+matching | UP |
| 注册 → me → 模拟充值 → balances | PASS |
| ticker / depth / public trades | PASS |
| 下单（LIMIT 挂单）→ openOrders → 撤单 | PASS |

## 运行方式

```bash
# 后端已启动后
cd frontend/exchange-web
npm install
npm run dev
# 浏览器打开 http://127.0.0.1:5173
```

## 范围外 / 非生产宣称

- 图表 K 线 UI、多交易对切换、盘口聚合档位
- 用户流私有 WS（订单推送）
- 压测、无障碍、移动端专项
- **不**等同生产交易终端或币安前端对等
