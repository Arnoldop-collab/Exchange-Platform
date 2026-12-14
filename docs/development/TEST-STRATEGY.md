# 测试策略

## 金字塔

1. 单元：撮合、状态机、分录平衡  
2. 集成：Testcontainers（PG/Kafka/Redis）  
3. API：Spring MockMvc / REST Assured  
4. 并发与幂等  
5. 故障恢复 / Replay  
6. 前端组件与 e2e（后期）

## 不变量（必须自动化）

1. 成交不重复结算  
2. 订单不重复冻结  
3. 成功账务借贷平衡  
4. executedQty ≤ origQty  
5. 订单簿可经日志恢复  
6. 不可撤销已成交部分  
7. 同分区无双主  
8. 行情故障不影响账本正确性  

## 纪律

未跑测试不得宣称通过；M0 验证范围：编译 + 健康检查 + Compose health。
