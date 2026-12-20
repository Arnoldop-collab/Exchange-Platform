package com.exchange.core.wallet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.exchange.core.common.api.BusinessException;
import com.exchange.core.ledger.service.LedgerService;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.core.RowMapper;

class CapitalConfigServiceTest {

    @Test
    void synthesizeAddressStable() {
        UUID id = UUID.fromString("11111111-1111-1111-1111-111111111111");
        String a = CapitalConfigService.synthesizeAddress(id, "BTC", "LOCAL");
        String b = CapitalConfigService.synthesizeAddress(id, "BTC", "LOCAL");
        assertEquals(a, b);
        assertTrue(a.startsWith("LOCAL-BTC-"));
    }

    @Test
    void rejectsNonLocalNetwork() {
        CapitalConfigService svc = new CapitalConfigService(mock(JdbcTemplate.class), mock(LedgerService.class));
        BusinessException ex = assertThrows(
                BusinessException.class, () -> svc.depositAddress(UUID.randomUUID(), "BTC", "ETH"));
        assertEquals("UNSUPPORTED_NETWORK", ex.getCode());
    }

    @Test
    void lightningRequiresAmountThenRejectsUnsupported() {
        CapitalConfigService svc = new CapitalConfigService(mock(JdbcTemplate.class), mock(LedgerService.class));
        BusinessException needAmt = assertThrows(
                BusinessException.class, () -> svc.depositAddress(UUID.randomUUID(), "BTC", "LIGHTNING", null));
        assertEquals("AMOUNT_REQUIRED", needAmt.getCode());
        BusinessException unsupported = assertThrows(
                BusinessException.class,
                () -> svc.depositAddress(UUID.randomUUID(), "BTC", "LIGHTNING", new BigDecimal("0.01")));
        assertEquals("UNSUPPORTED_NETWORK", unsupported.getCode());
    }

    @Test
    void depositAddressRejectsWhenDepositDisabled() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq("USDT")))
                .thenAnswer(inv -> {
                    ResultSetExtractor<?> ex = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    stubUsdtLimits(rs);
                    when(rs.getBoolean("deposit_enable")).thenReturn(false);
                    return ex.extractData(rs);
                });
        CapitalConfigService svc = new CapitalConfigService(jdbc, mock(LedgerService.class));
        BusinessException ex = assertThrows(
                BusinessException.class, () -> svc.depositAddress(UUID.randomUUID(), "USDT", "LOCAL"));
        assertEquals("DEPOSIT_DISABLED", ex.getCode());
    }

    @Test
    void localDepositUrlFormat() {
        assertEquals(
                "local://explorer/USDT/LOCAL-USDT-0123456789abcdef",
                CapitalConfigService.localDepositUrl("USDT", "LOCAL-USDT-0123456789abcdef"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void configGetAllIncludesLocalNetwork() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        stubGetAllQueries(jdbc, List.of(assetRow("USDT", "Tether USD", false)), List.of("USDT"), List.of());
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq("USDT")))
                .thenAnswer(inv -> {
                    ResultSetExtractor<?> ex = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    when(rs.next()).thenReturn(true);
                    stubUsdtLimits(rs);
                    return ex.extractData(rs);
                });
        LedgerService ledger = mock(LedgerService.class);
        when(ledger.listBalances(any())).thenReturn(List.of());
        CapitalConfigService svc = new CapitalConfigService(jdbc, ledger);
        List<Map<String, Object>> rows = svc.configGetAll(UUID.randomUUID());
        assertEquals(1, rows.size());
        assertEquals("USDT", rows.get(0).get("coin"));
        assertEquals("0", rows.get(0).get("withdrawing"));
        assertEquals(false, rows.get(0).get("isLegalMoney"));
        assertEquals(true, rows.get(0).get("trading"));
        List<Map<String, Object>> nets = (List<Map<String, Object>>) rows.get(0).get("networkList");
        assertEquals("LOCAL", nets.get(0).get("network"));
        assertEquals("Local Simulated Network (USDT)", nets.get(0).get("name"));
        assertEquals("1", nets.get(0).get("withdrawInternalMin"));
        assertEquals("0.01", nets.get(0).get("depositDust"));
        assertEquals(1, nets.get(0).get("minConfirm"));
        assertEquals(0, nets.get(0).get("unLockConfirm"));
        assertEquals("1", nets.get(0).get("withdrawFee"));
        assertEquals(5, nets.get(0).get("estimatedArrivalTime"));
        assertEquals(true, nets.get(0).get("depositEnable"));
        assertEquals(true, nets.get(0).get("withdrawEnable"));
        assertEquals("", nets.get(0).get("depositDesc"));
        assertEquals("", nets.get(0).get("withdrawDesc"));
        assertEquals(false, nets.get(0).get("busy"));
        assertEquals("0.01", nets.get(0).get("withdrawIntegerMultiple"));
        assertEquals(1L, nets.get(0).get("denomination"));
        assertEquals(false, nets.get(0).get("withdrawTag"));
        assertEquals(false, nets.get(0).get("sameAddress"));
        assertEquals("", nets.get(0).get("memoRegex"));
        assertEquals("LOCAL-USDT-CONTRACT", nets.get(0).get("contractAddress"));
        assertEquals("local://explorer/token/", nets.get(0).get("contractAddressUrl"));
        assertEquals(
                "LOCAL USDT: memo not required unless withdrawTag is enabled",
                nets.get(0).get("specialTips"));
        assertEquals("Mainnet signing disabled; LOCAL apply only", nets.get(0).get("specialWithdrawTips"));
        assertFalse(nets.get(0).containsKey("resetAddressStatus"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void configGetAllProjectsDescOnlyWhenDisabled() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        stubGetAllQueries(jdbc, List.of(assetRow("USDT", "Tether USD", false)), List.of("USDT"), List.of());
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq("USDT")))
                .thenAnswer(inv -> {
                    ResultSetExtractor<?> ex = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    stubUsdtLimits(rs);
                    when(rs.getBoolean("deposit_enable")).thenReturn(false);
                    when(rs.getBoolean("withdraw_enable")).thenReturn(false);
                    return ex.extractData(rs);
                });
        LedgerService ledger = mock(LedgerService.class);
        when(ledger.listBalances(any())).thenReturn(List.of());
        List<Map<String, Object>> nets =
                (List<Map<String, Object>>)
                        new CapitalConfigService(jdbc, ledger)
                                .configGetAll(UUID.randomUUID())
                                .get(0)
                                .get("networkList");
        assertEquals(false, nets.get(0).get("depositEnable"));
        assertEquals(false, nets.get(0).get("withdrawEnable"));
        assertEquals("Deposit suspended", nets.get(0).get("depositDesc"));
        assertEquals("Withdraw suspended", nets.get(0).get("withdrawDesc"));
        // Policy tip remains even when withdraw disabled.
        assertEquals("Mainnet signing disabled; LOCAL apply only", nets.get(0).get("specialWithdrawTips"));
    }

    @Test
    void depositWithdrawDescHelpers() {
        CapitalConfigService.NetworkLimits ok = CapitalConfigService.NetworkLimits.DEFAULTS;
        assertEquals("", ok.depositEnable() ? "" : CapitalConfigService.depositDesc(ok));
        CapitalConfigService.NetworkLimits busy =
                new CapitalConfigService.NetworkLimits(
                        ok.withdrawInternalMin(),
                        ok.depositDust(),
                        ok.withdrawMin(),
                        ok.withdrawMax(),
                        ok.minConfirm(),
                        ok.unLockConfirm(),
                        ok.withdrawFee(),
                        ok.estimatedArrivalTime(),
                        false,
                        false,
                        true,
                        ok.withdrawIntegerMultiple(),
                        ok.denomination(),
                        ok.withdrawTag(),
                        ok.contractAddress(),
                        ok.contractAddressUrl(),
                        ok.specialTips(),
                        ok.specialWithdrawTips(),
                        ok.networkName());
        assertEquals("Network busy", CapitalConfigService.depositDesc(busy));
        assertEquals("Network busy", CapitalConfigService.withdrawDesc(busy));
    }

    @Test
    @SuppressWarnings("unchecked")
    void configGetAllProjectsPendingWithdrawing() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        UUID accountId = UUID.randomUUID();
        Map<String, Object> w = new LinkedHashMap<>();
        w.put("coin", "USDT");
        w.put("qty", new BigDecimal("12.5"));
        stubGetAllQueries(jdbc, List.of(assetRow("USDT", "Tether USD", false)), List.of("USDT"), List.of(w));
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq("USDT")))
                .thenAnswer(inv -> {
                    ResultSetExtractor<?> ex = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    when(rs.next()).thenReturn(true);
                    stubUsdtLimits(rs);
                    return ex.extractData(rs);
                });
        LedgerService ledger = mock(LedgerService.class);
        when(ledger.listBalances(any())).thenReturn(List.of());
        CapitalConfigService svc = new CapitalConfigService(jdbc, ledger);
        List<Map<String, Object>> rows = svc.configGetAll(accountId);
        assertEquals("12.5", rows.get(0).get("withdrawing"));
    }

    @Test
    void configGetAllProjectsTradingFromTradableSymbols() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        stubGetAllQueries(
                jdbc,
                List.of(
                        assetRow("BTC", "Bitcoin", false),
                        assetRow("ORPHAN", "Orphan Coin", false)),
                List.of("BTC"),
                List.of());
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), anyString()))
                .thenAnswer(inv -> {
                    ResultSetExtractor<?> ex = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    when(rs.next()).thenReturn(true);
                    stubUsdtLimits(rs);
                    return ex.extractData(rs);
                });
        LedgerService ledger = mock(LedgerService.class);
        when(ledger.listBalances(any())).thenReturn(List.of());
        CapitalConfigService svc = new CapitalConfigService(jdbc, ledger);
        List<Map<String, Object>> rows = svc.configGetAll(UUID.randomUUID());
        assertEquals(true, rows.get(0).get("trading"));
        assertEquals(false, rows.get(1).get("trading"));
    }

    @Test
    void withdrawInternalMinDefaultsWhenMissing() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq("XYZ")))
                .thenAnswer(inv -> {
                    ResultSetExtractor<?> ex = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    when(rs.next()).thenReturn(false);
                    return ex.extractData(rs);
                });
        assertEquals(0, new CapitalConfigService(jdbc, mock(LedgerService.class))
                .withdrawInternalMin("XYZ")
                .compareTo(BigDecimal.ZERO));
    }

    @Test
    void assertAboveDepositDustRejectsBelow() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq("USDT")))
                .thenAnswer(inv -> {
                    ResultSetExtractor<?> ex = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    when(rs.next()).thenReturn(true);
                    stubUsdtLimits(rs);
                    return ex.extractData(rs);
                });
        CapitalConfigService svc = new CapitalConfigService(jdbc, mock(LedgerService.class));
        BusinessException ex = assertThrows(
                BusinessException.class, () -> svc.assertAboveDepositDust("USDT", new BigDecimal("0.001")));
        assertEquals("DEPOSIT_DUST", ex.getCode());
        svc.assertAboveDepositDust("USDT", new BigDecimal("0.01"));
    }

    @Test
    void minConfirmAndUnLockConfirmFromLimits() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq("BTC")))
                .thenAnswer(inv -> {
                    ResultSetExtractor<?> ex = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    when(rs.next()).thenReturn(true);
                    when(rs.getBigDecimal("withdraw_internal_min")).thenReturn(new BigDecimal("0.0001"));
                    when(rs.getBigDecimal("deposit_dust")).thenReturn(new BigDecimal("0.000001"));
                    when(rs.getBigDecimal("withdraw_min")).thenReturn(new BigDecimal("0.0001"));
                    when(rs.getBigDecimal("withdraw_max")).thenReturn(new BigDecimal("9999999999"));
                    when(rs.getInt("min_confirm")).thenReturn(2);
                    when(rs.getInt("unlock_confirm")).thenReturn(3);
                    when(rs.getBigDecimal("withdraw_fee")).thenReturn(new BigDecimal("0.0005"));
                    when(rs.getInt("estimated_arrival_time")).thenReturn(30);
                    when(rs.getBoolean("deposit_enable")).thenReturn(true);
                    when(rs.getBoolean("withdraw_enable")).thenReturn(true);
                    when(rs.getBoolean("busy")).thenReturn(false);
                    when(rs.getBigDecimal("withdraw_integer_multiple")).thenReturn(new BigDecimal("0.00000001"));
                    when(rs.getLong("denomination")).thenReturn(1L);
                    when(rs.getBoolean("withdraw_tag")).thenReturn(false);
                    when(rs.getString("contract_address")).thenReturn("");
                    when(rs.getString("contract_address_url")).thenReturn("");
                    when(rs.getString("special_tips")).thenReturn("LOCAL simulated network only");
                    when(rs.getString("special_withdraw_tips")).thenReturn("");
                    when(rs.getString("network_name")).thenReturn("Local Simulated Network");
                    return ex.extractData(rs);
                });
        CapitalConfigService svc = new CapitalConfigService(jdbc, mock(LedgerService.class));
        assertEquals(2, svc.minConfirm("BTC"));
        assertEquals(3, svc.unLockConfirm("BTC"));
        assertEquals(0, svc.withdrawFee("BTC").compareTo(new BigDecimal("0.0005")));
        assertEquals(30, svc.estimatedArrivalTime("BTC"));
    }

    private static void stubUsdtLimits(java.sql.ResultSet rs) throws Exception {
        when(rs.next()).thenReturn(true);
        when(rs.getBigDecimal("withdraw_internal_min")).thenReturn(new BigDecimal("1"));
        when(rs.getBigDecimal("deposit_dust")).thenReturn(new BigDecimal("0.01"));
        when(rs.getBigDecimal("withdraw_min")).thenReturn(new BigDecimal("1"));
        when(rs.getBigDecimal("withdraw_max")).thenReturn(new BigDecimal("9999999999"));
        when(rs.getInt("min_confirm")).thenReturn(1);
        when(rs.getInt("unlock_confirm")).thenReturn(0);
        when(rs.getBigDecimal("withdraw_fee")).thenReturn(new BigDecimal("1"));
        when(rs.getInt("estimated_arrival_time")).thenReturn(5);
        when(rs.getBoolean("deposit_enable")).thenReturn(true);
        when(rs.getBoolean("withdraw_enable")).thenReturn(true);
        when(rs.getBoolean("busy")).thenReturn(false);
        when(rs.getBigDecimal("withdraw_integer_multiple")).thenReturn(new BigDecimal("0.01"));
        when(rs.getLong("denomination")).thenReturn(1L);
        when(rs.getBoolean("withdraw_tag")).thenReturn(false);
        when(rs.getString("contract_address")).thenReturn("LOCAL-USDT-CONTRACT");
        when(rs.getString("contract_address_url")).thenReturn("local://explorer/token/");
        when(rs.getString("special_tips"))
                .thenReturn("LOCAL USDT: memo not required unless withdrawTag is enabled");
        when(rs.getString("special_withdraw_tips"))
                .thenReturn("Mainnet signing disabled; LOCAL apply only");
        when(rs.getString("network_name")).thenReturn("Local Simulated Network (USDT)");
    }

    private static Map<String, Object> assetRow(String code, String name, boolean legalMoney) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("code", code);
        m.put("name", name);
        m.put("isLegalMoney", legalMoney);
        return m;
    }

    @SuppressWarnings("unchecked")
    private static void stubGetAllQueries(
            JdbcTemplate jdbc,
            List<Map<String, Object>> assets,
            List<String> tradingAssets,
            List<Map<String, Object>> withdrawingRows) {
        when(jdbc.query(any(String.class), any(RowMapper.class), any())).thenAnswer(inv -> {
            String sql = inv.getArgument(0);
            if (sql.contains("capital_withdraw_applies")) {
                return withdrawingRows;
            }
            throw new AssertionError("unexpected parameterized query: " + sql);
        });
        when(jdbc.query(any(String.class), any(RowMapper.class))).thenAnswer(inv -> {
            String sql = inv.getArgument(0);
            if (sql.contains("symbols") && sql.contains("TRADING")) {
                return tradingAssets;
            }
            if (sql.contains("FROM assets") || sql.contains("from assets")) {
                return assets;
            }
            throw new AssertionError("unexpected query: " + sql);
        });
    }

    @Test
    void assertWithdrawAmountRejectsStepAndMin() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq("USDT")))
                .thenAnswer(inv -> {
                    ResultSetExtractor<?> ex = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    stubUsdtLimits(rs);
                    return ex.extractData(rs);
                });
        CapitalConfigService svc = new CapitalConfigService(jdbc, mock(LedgerService.class));
        BusinessException step = assertThrows(
                BusinessException.class, () -> svc.assertWithdrawAmount("USDT", new BigDecimal("1.005")));
        assertEquals("WITHDRAW_STEP", step.getCode());
        BusinessException min = assertThrows(
                BusinessException.class, () -> svc.assertWithdrawAmount("USDT", new BigDecimal("0.5")));
        assertEquals("BELOW_WITHDRAW_MIN", min.getCode());
        svc.assertWithdrawAmount("USDT", new BigDecimal("1.00"));
    }

    @Test
    void assertDepositAllowedRejectsBusyAndDisabled() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq("USDT")))
                .thenAnswer(inv -> {
                    ResultSetExtractor<?> ex = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    stubUsdtLimits(rs);
                    when(rs.getBoolean("busy")).thenReturn(true);
                    return ex.extractData(rs);
                });
        CapitalConfigService svc = new CapitalConfigService(jdbc, mock(LedgerService.class));
        BusinessException busy = assertThrows(BusinessException.class, () -> svc.assertDepositAllowed("USDT"));
        assertEquals("NETWORK_BUSY", busy.getCode());

        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq("USDT")))
                .thenAnswer(inv -> {
                    ResultSetExtractor<?> ex = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    stubUsdtLimits(rs);
                    when(rs.getBoolean("deposit_enable")).thenReturn(false);
                    return ex.extractData(rs);
                });
        BusinessException disabled =
                assertThrows(BusinessException.class, () -> svc.assertDepositAllowed("USDT"));
        assertEquals("DEPOSIT_DISABLED", disabled.getCode());
    }

    @Test
    void assertWithdrawAllowedRejectsDisabled() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq("BTC")))
                .thenAnswer(inv -> {
                    ResultSetExtractor<?> ex = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    when(rs.next()).thenReturn(true);
                    when(rs.getBigDecimal("withdraw_internal_min")).thenReturn(new BigDecimal("0.0001"));
                    when(rs.getBigDecimal("deposit_dust")).thenReturn(new BigDecimal("0.000001"));
                    when(rs.getBigDecimal("withdraw_min")).thenReturn(new BigDecimal("0.0001"));
                    when(rs.getBigDecimal("withdraw_max")).thenReturn(new BigDecimal("9999999999"));
                    when(rs.getInt("min_confirm")).thenReturn(2);
                    when(rs.getInt("unlock_confirm")).thenReturn(3);
                    when(rs.getBigDecimal("withdraw_fee")).thenReturn(new BigDecimal("0.0005"));
                    when(rs.getInt("estimated_arrival_time")).thenReturn(30);
                    when(rs.getBoolean("deposit_enable")).thenReturn(true);
                    when(rs.getBoolean("withdraw_enable")).thenReturn(false);
                    when(rs.getBoolean("busy")).thenReturn(false);
                    when(rs.getBigDecimal("withdraw_integer_multiple")).thenReturn(new BigDecimal("0.00000001"));
                    when(rs.getLong("denomination")).thenReturn(1L);
                    when(rs.getBoolean("withdraw_tag")).thenReturn(false);
                    when(rs.getString("contract_address")).thenReturn("");
                    when(rs.getString("contract_address_url")).thenReturn("");
                    when(rs.getString("special_tips")).thenReturn("");
                    when(rs.getString("special_withdraw_tips")).thenReturn("");
                    when(rs.getString("network_name")).thenReturn("Local Simulated Network");
                    return ex.extractData(rs);
                });
        CapitalConfigService svc = new CapitalConfigService(jdbc, mock(LedgerService.class));
        BusinessException ex = assertThrows(BusinessException.class, () -> svc.assertWithdrawAllowed("BTC"));
        assertEquals("WITHDRAW_DISABLED", ex.getCode());
    }

    @Test
    void assertAddressFormatRejectsBadAddressAndMemo() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq("USDT")))
                .thenAnswer(inv -> {
                    ResultSetExtractor<?> ex = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    stubUsdtLimits(rs);
                    when(rs.getBoolean("withdraw_tag")).thenReturn(true);
                    return ex.extractData(rs);
                });
        CapitalConfigService svc = new CapitalConfigService(jdbc, mock(LedgerService.class));
        BusinessException badAddr = assertThrows(
                BusinessException.class,
                () -> svc.assertAddressFormat("USDT", "not-a-local-address", "ok-memo"));
        assertEquals("INVALID_ADDRESS", badAddr.getCode());
        BusinessException badMemo = assertThrows(
                BusinessException.class,
                () -> svc.assertAddressFormat(
                        "USDT",
                        "LOCAL-USDT-0123456789abcdef",
                        "bad memo with spaces!!!"));
        assertEquals("INVALID_ADDRESS_TAG", badMemo.getCode());
        svc.assertAddressFormat("USDT", "LOCAL-USDT-0123456789abcdef", "memo-1");
        svc.assertAddressFormat("USDT", null, null);
    }

    @Test
    void assertAddressTagRejectsWhenUnsupportedOrRequired() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq("USDT")))
                .thenAnswer(inv -> {
                    ResultSetExtractor<?> ex = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    stubUsdtLimits(rs);
                    return ex.extractData(rs);
                });
        CapitalConfigService svc = new CapitalConfigService(jdbc, mock(LedgerService.class));
        BusinessException unsupported = assertThrows(
                BusinessException.class, () -> svc.assertAddressTag("USDT", "memo-1"));
        assertEquals("TAG_NOT_SUPPORTED", unsupported.getCode());
        svc.assertAddressTag("USDT", null);
        svc.assertAddressTag("USDT", "  ");

        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq("USDT")))
                .thenAnswer(inv -> {
                    ResultSetExtractor<?> ex = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    stubUsdtLimits(rs);
                    when(rs.getBoolean("withdraw_tag")).thenReturn(true);
                    return ex.extractData(rs);
                });
        BusinessException required =
                assertThrows(BusinessException.class, () -> svc.assertAddressTag("USDT", null));
        assertEquals("TAG_REQUIRED", required.getCode());
        svc.assertAddressTag("USDT", "123456");
    }

    @Test
    @SuppressWarnings("unchecked")
    void configGetAllProjectsMemoRegexWhenWithdrawTag() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        stubGetAllQueries(jdbc, List.of(assetRow("USDT", "Tether USD", false)), List.of("USDT"), List.of());
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq("USDT")))
                .thenAnswer(inv -> {
                    ResultSetExtractor<?> ex = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    stubUsdtLimits(rs);
                    when(rs.getBoolean("withdraw_tag")).thenReturn(true);
                    return ex.extractData(rs);
                });
        LedgerService ledger = mock(LedgerService.class);
        when(ledger.listBalances(any())).thenReturn(List.of());
        CapitalConfigService svc = new CapitalConfigService(jdbc, ledger);
        List<Map<String, Object>> nets =
                (List<Map<String, Object>>) svc.configGetAll(UUID.randomUUID()).get(0).get("networkList");
        assertEquals(true, nets.get(0).get("withdrawTag"));
        assertEquals(true, nets.get(0).get("sameAddress"));
        assertTrue(((String) nets.get(0).get("memoRegex")).contains("0-9"));
    }

    @Test
    void updateNetworkContractWritesAndRejectsMissing() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq("NOSUCH"))).thenReturn(null);
        CapitalConfigService svc = new CapitalConfigService(jdbc, mock(LedgerService.class));
        BusinessException missing =
                assertThrows(BusinessException.class, () -> svc.updateNetworkContract("NOSUCH", "x", "y"));
        assertEquals("ASSET_NOT_FOUND", missing.getCode());

        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq("USDT")))
                .thenAnswer(inv -> {
                    ResultSetExtractor<?> ex = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    stubUsdtLimits(rs);
                    return ex.extractData(rs);
                });
        when(jdbc.update(anyString(), any(), any(), eq("USDT"))).thenReturn(1);
        Map<String, Object> out = svc.updateNetworkContract("USDT", " 0xabc ", " https://x/ ");
        assertEquals("0xabc", out.get("contractAddress"));
        assertEquals("https://x/", out.get("contractAddressUrl"));
    }

    @Test
    void updateNetworkTipsWritesAndRejectsMissing() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq("NOSUCH"))).thenReturn(null);
        CapitalConfigService svc = new CapitalConfigService(jdbc, mock(LedgerService.class));
        BusinessException missing =
                assertThrows(BusinessException.class, () -> svc.updateNetworkTips("NOSUCH", "a", "b"));
        assertEquals("ASSET_NOT_FOUND", missing.getCode());

        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq("USDT")))
                .thenAnswer(inv -> {
                    ResultSetExtractor<?> ex = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    stubUsdtLimits(rs);
                    return ex.extractData(rs);
                });
        when(jdbc.update(anyString(), any(), any(), eq("USDT"))).thenReturn(1);
        Map<String, Object> out = svc.updateNetworkTips("USDT", " tip-a ", " tip-b ");
        assertEquals("tip-a", out.get("specialTips"));
        assertEquals("tip-b", out.get("specialWithdrawTips"));
    }

    @Test
    void updateNetworkNameAndLegalMoney() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq("USDT")))
                .thenAnswer(inv -> {
                    ResultSetExtractor<?> ex = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    // exists check returns 1
                    when(rs.next()).thenReturn(true);
                    return 1;
                });
        when(jdbc.update(anyString(), eq("Local USDT Net"), eq("USDT"))).thenReturn(1);
        when(jdbc.update(anyString(), eq(true), eq("USDT"))).thenReturn(1);
        CapitalConfigService svc = new CapitalConfigService(jdbc, mock(LedgerService.class));
        Map<String, Object> name = svc.updateNetworkName("USDT", " Local USDT Net ");
        assertEquals("Local USDT Net", name.get("name"));
        Map<String, Object> legal = svc.updateAssetLegalMoney("USDT", true);
        assertEquals(true, legal.get("isLegalMoney"));
        BusinessException blank =
                assertThrows(BusinessException.class, () -> svc.updateNetworkName("USDT", "  "));
        assertEquals("NETWORK_NAME_REQUIRED", blank.getCode());
    }
}
