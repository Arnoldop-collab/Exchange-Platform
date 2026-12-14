# API 约定

## 基础

- Base path: `/api/v1`
- JSON；UTF-8
- 时间：ISO-8601 UTC
- 金额数量：字符串小数，避免 IEEE 精度问题
- 鉴权：`Authorization: Bearer <accessToken>`
- 幂等：`Idempotency-Key` 或 `clientOrderId`

## 统一响应

```json
{
  "code": "OK",
  "message": "success",
  "traceId": "…",
  "data": {}
}
```

错误：`code` 为稳定错误码；HTTP 状态语义化（400/401/403/404/409/429/500）。

## 版本与兼容

- URL 含版本；破坏性变更升版本
- 字段只增不改语义；废弃先标记

## 模式头（建议）

`X-Exchange-Mode: LOCAL | TESTNET | MARKET_DATA`
