package com.exchange.core.wallet;

import com.exchange.core.common.api.BusinessException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Binance Spot withdraw address whitelist (LOCAL).
 * Mainnet withdraw signing remains disabled; whitelist still enforces LOCAL simulate withdraw destinations.
 */
@Service
public class WithdrawAddressService {

    public static final String NETWORK_LOCAL = "LOCAL";

    private final JdbcTemplate jdbc;
    private final CapitalConfigService capitalConfigService;

    public WithdrawAddressService(JdbcTemplate jdbc, CapitalConfigService capitalConfigService) {
        this.jdbc = jdbc;
        this.capitalConfigService = capitalConfigService;
    }

    /** Binance Spot {@code GET /sapi/v1/capital/withdraw/address/list}. */
    public List<Map<String, Object>> list(UUID accountId) {
        return jdbc.query(
                """
                SELECT coin, network, address, address_tag, name, origin, origin_type, white_status
                FROM capital_withdraw_addresses
                WHERE account_id = ?
                ORDER BY coin, id
                """,
                (rs, i) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("address", rs.getString("address"));
                    m.put("addressTag", rs.getString("address_tag") == null ? "" : rs.getString("address_tag"));
                    m.put("coin", rs.getString("coin"));
                    m.put("name", rs.getString("name") == null ? "" : rs.getString("name"));
                    m.put("network", rs.getString("network"));
                    m.put("origin", rs.getString("origin") == null ? "" : rs.getString("origin"));
                    m.put("originType", rs.getString("origin_type"));
                    m.put("whiteStatus", rs.getBoolean("white_status"));
                    return m;
                },
                accountId);
    }

    /**
     * LOCAL ops: add a withdraw address to the whitelist.
     * Only {@code LOCAL} network is accepted (mainnet withdraw disabled).
     */
    @Transactional
    public Map<String, Object> add(
            UUID accountId,
            String coin,
            String address,
            String network,
            String addressTag,
            String name,
            String origin,
            String originType) {
        if (coin == null || coin.isBlank()) {
            throw new BusinessException("COIN_REQUIRED", "coin is required", HttpStatus.BAD_REQUEST);
        }
        if (address == null || address.isBlank()) {
            throw new BusinessException("ADDRESS_REQUIRED", "address is required", HttpStatus.BAD_REQUEST);
        }
        String asset = coin.trim().toUpperCase();
        String net = (network == null || network.isBlank()) ? NETWORK_LOCAL : network.trim().toUpperCase();
        if (!NETWORK_LOCAL.equals(net)) {
            throw new BusinessException(
                    "UNSUPPORTED_NETWORK",
                    "Only LOCAL network is available (mainnet withdraw disabled)",
                    HttpStatus.BAD_REQUEST);
        }
        Integer enabled = jdbc.query(
                "SELECT 1 FROM assets WHERE code = ? AND status = 'ENABLED'",
                rs -> rs.next() ? 1 : null,
                asset);
        if (enabled == null) {
            throw new BusinessException("ASSET_NOT_FOUND", "Unknown or disabled coin", HttpStatus.BAD_REQUEST);
        }
        String addr = address.trim();
        if (addr.length() > 256) {
            throw new BusinessException("INVALID_ADDRESS", "address too long", HttpStatus.BAD_REQUEST);
        }
        capitalConfigService.assertAddressTag(asset, addressTag);
        capitalConfigService.assertAddressFormat(asset, addr, addressTag);
        String tag = addressTag == null ? "" : addressTag.trim();
        String label = name == null ? "" : name.trim();
        if (label.length() > 64) {
            label = label.substring(0, 64);
        }
        String orig = origin == null ? "" : origin.trim();
        String origType =
                (originType == null || originType.isBlank()) ? "others" : originType.trim();

        try {
            jdbc.update(
                    """
                    INSERT INTO capital_withdraw_addresses (
                        account_id, coin, network, address, address_tag, name, origin, origin_type, white_status)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, TRUE)
                    """,
                    accountId,
                    asset,
                    net,
                    addr,
                    tag,
                    label,
                    orig,
                    origType);
        } catch (DuplicateKeyException ex) {
            throw new BusinessException(
                    "ADDRESS_EXISTS", "Withdraw address already whitelisted", HttpStatus.CONFLICT);
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("address", addr);
        out.put("addressTag", tag);
        out.put("coin", asset);
        out.put("name", label);
        out.put("network", net);
        out.put("origin", orig);
        out.put("originType", origType);
        out.put("whiteStatus", true);
        return out;
    }

    /** LOCAL ops: remove a whitelist entry. */
    @Transactional
    public Map<String, Object> remove(UUID accountId, String coin, String address, String network, String addressTag) {
        if (coin == null || coin.isBlank() || address == null || address.isBlank()) {
            throw new BusinessException(
                    "PARAMS_REQUIRED", "coin and address are required", HttpStatus.BAD_REQUEST);
        }
        String asset = coin.trim().toUpperCase();
        String net = (network == null || network.isBlank()) ? NETWORK_LOCAL : network.trim().toUpperCase();
        String tag = addressTag == null ? "" : addressTag.trim();
        int n = jdbc.update(
                """
                DELETE FROM capital_withdraw_addresses
                WHERE account_id = ? AND coin = ? AND network = ? AND address = ? AND address_tag = ?
                """,
                accountId,
                asset,
                net,
                address.trim(),
                tag);
        if (n == 0) {
            throw new BusinessException("ADDRESS_NOT_FOUND", "Whitelist entry not found", HttpStatus.NOT_FOUND);
        }
        return Map.of(
                "removed", true,
                "coin", asset,
                "address", address.trim(),
                "network", net,
                "addressTag", tag);
    }

    /**
     * When the account has any whitelisted address for the coin, {@code address} must match a
     * whiteStatus=true entry. Empty whitelist → no gate (legacy simulate withdraw).
     */
    public void assertWithdrawAllowed(UUID accountId, String coin, String address, String network, String addressTag) {
        String asset = coin.trim().toUpperCase();
        Integer count = jdbc.query(
                "SELECT COUNT(*) FROM capital_withdraw_addresses WHERE account_id = ? AND coin = ?",
                rs -> rs.next() ? rs.getInt(1) : 0,
                accountId,
                asset);
        if (count == null || count == 0) {
            return;
        }
        if (address == null || address.isBlank()) {
            throw new BusinessException(
                    "ADDRESS_REQUIRED",
                    "Withdraw address required when whitelist is configured for " + asset,
                    HttpStatus.BAD_REQUEST);
        }
        String net = (network == null || network.isBlank()) ? NETWORK_LOCAL : network.trim().toUpperCase();
        String tag = addressTag == null ? "" : addressTag.trim();
        Integer ok = jdbc.query(
                """
                SELECT 1 FROM capital_withdraw_addresses
                WHERE account_id = ? AND coin = ? AND network = ? AND address = ? AND address_tag = ?
                  AND white_status = TRUE
                """,
                rs -> rs.next() ? 1 : null,
                accountId,
                asset,
                net,
                address.trim(),
                tag);
        if (ok == null) {
            throw new BusinessException(
                    "ADDRESS_NOT_WHITELISTED",
                    "Withdraw address is not on the whitelist",
                    HttpStatus.BAD_REQUEST);
        }
    }

    public boolean hasWhitelist(UUID accountId, String coin) {
        Integer count = jdbc.query(
                "SELECT COUNT(*) FROM capital_withdraw_addresses WHERE account_id = ? AND coin = ?",
                rs -> rs.next() ? rs.getInt(1) : 0,
                accountId,
                coin.trim().toUpperCase());
        return count != null && count > 0;
    }
}
