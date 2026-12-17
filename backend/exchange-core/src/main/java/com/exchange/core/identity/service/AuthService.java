package com.exchange.core.identity.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.exchange.core.account.domain.AccountEntity;
import com.exchange.core.account.mapper.AccountMapper;
import com.exchange.core.common.api.BusinessException;
import com.exchange.core.identity.api.AuthDtos.LoginRequest;
import com.exchange.core.identity.api.AuthDtos.RegisterRequest;
import com.exchange.core.identity.api.AuthDtos.TokenResponse;
import com.exchange.core.identity.api.AuthDtos.UserProfile;
import com.exchange.core.identity.domain.UserEntity;
import com.exchange.core.identity.mapper.UserMapper;
import com.exchange.core.identity.mfa.MfaService;
import com.exchange.core.identity.security.JwtService;
import com.exchange.core.identity.security.RefreshTokens;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserMapper userMapper;
    private final AccountMapper accountMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final JdbcTemplate jdbcTemplate;
    private final MfaService mfaService;

    public AuthService(
            UserMapper userMapper,
            AccountMapper accountMapper,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            JdbcTemplate jdbcTemplate,
            MfaService mfaService) {
        this.userMapper = userMapper;
        this.accountMapper = accountMapper;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.jdbcTemplate = jdbcTemplate;
        this.mfaService = mfaService;
    }

    @Transactional
    public TokenResponse register(RegisterRequest request) {
        Long exists = userMapper.selectCount(new LambdaQueryWrapper<UserEntity>()
                .eq(UserEntity::getEmail, request.email().trim().toLowerCase()));
        if (exists != null && exists > 0) {
            throw new BusinessException("EMAIL_EXISTS", "Email already registered", HttpStatus.CONFLICT);
        }

        OffsetDateTime now = OffsetDateTime.now();
        UUID userId = UUID.randomUUID();
        UserEntity user = new UserEntity();
        user.setId(userId);
        user.setEmail(request.email().trim().toLowerCase());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setDisplayName(request.displayName() == null || request.displayName().isBlank()
                ? request.email().split("@")[0]
                : request.displayName().trim());
        user.setStatus("ACTIVE");
        user.setLocale("zh-CN");
        user.setTimezone("UTC");
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        userMapper.insert(user);

        Long roleId = userMapper.findRoleIdByCode("USER");
        if (roleId == null) {
            throw new BusinessException("ROLE_MISSING", "Default USER role missing", HttpStatus.INTERNAL_SERVER_ERROR);
        }
        jdbcTemplate.update("INSERT INTO user_roles(user_id, role_id) VALUES (?, ?)", userId, roleId);

        UUID accountId = UUID.randomUUID();
        AccountEntity account = new AccountEntity();
        account.setId(accountId);
        account.setUserId(userId);
        account.setAccountType("SPOT");
        account.setMode("LOCAL");
        account.setStatus("ACTIVE");
        account.setCreatedAt(now);
        accountMapper.insert(account);

        // LOCAL Funding wallet (Binance MAIN↔FUNDING); futures wallets remain deferred.
        AccountEntity funding = new AccountEntity();
        funding.setId(UUID.randomUUID());
        funding.setUserId(userId);
        funding.setAccountType("FUNDING");
        funding.setMode("LOCAL");
        funding.setStatus("ACTIVE");
        funding.setCreatedAt(now);
        accountMapper.insert(funding);

        jdbcTemplate.update(
                "INSERT INTO audit_logs(actor_id, action, resource, result, detail) VALUES (?,?,?,?,?)",
                userId,
                "USER_REGISTER",
                "users/" + userId,
                "SUCCESS",
                "mode=LOCAL");

        return issueTokens(user, accountId);
    }

    public TokenResponse login(LoginRequest request) {
        UserEntity user = userMapper.selectOne(new LambdaQueryWrapper<UserEntity>()
                .eq(UserEntity::getEmail, request.email().trim().toLowerCase()));
        if (user == null || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new BusinessException("INVALID_CREDENTIALS", "Invalid email or password", HttpStatus.UNAUTHORIZED);
        }
        if (!"ACTIVE".equals(user.getStatus())) {
            throw new BusinessException("USER_DISABLED", "User is not active", HttpStatus.FORBIDDEN);
        }

        mfaService.assertTotpIfEnabled(user.getId(), request.totpCode());

        AccountEntity account = accountMapper.selectOne(new LambdaQueryWrapper<AccountEntity>()
                .eq(AccountEntity::getUserId, user.getId())
                .eq(AccountEntity::getAccountType, "SPOT")
                .eq(AccountEntity::getMode, "LOCAL"));
        if (account == null) {
            throw new BusinessException("ACCOUNT_MISSING", "Spot account missing", HttpStatus.INTERNAL_SERVER_ERROR);
        }

        jdbcTemplate.update(
                "INSERT INTO audit_logs(actor_id, action, resource, result) VALUES (?,?,?,?)",
                user.getId(),
                "USER_LOGIN",
                "users/" + user.getId(),
                "SUCCESS");

        return issueTokens(user, account.getId());
    }

    public UserProfile me(UUID userId) {
        UserEntity user = userMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException("USER_NOT_FOUND", "User not found", HttpStatus.NOT_FOUND);
        }
        AccountEntity account = accountMapper.selectOne(new LambdaQueryWrapper<AccountEntity>()
                .eq(AccountEntity::getUserId, userId)
                .eq(AccountEntity::getAccountType, "SPOT")
                .eq(AccountEntity::getMode, "LOCAL"));
        List<String> roles = userMapper.findRoleCodesByUserId(userId);
        return new UserProfile(
                user.getId(),
                user.getEmail(),
                user.getDisplayName(),
                user.getStatus(),
                roles,
                account != null ? account.getId() : null,
                mfaService.isEnabled(userId));
    }

    /**
     * Rotate refresh token and issue a new access token. Reused / revoked / expired tokens fail.
     */
    @Transactional
    public TokenResponse refresh(String refreshTokenPlain) {
        if (refreshTokenPlain == null || refreshTokenPlain.isBlank()) {
            throw new BusinessException("INVALID_REFRESH", "refreshToken required", HttpStatus.UNAUTHORIZED);
        }
        String hash = RefreshTokens.sha256Hex(refreshTokenPlain.trim());
        Map<String, Object> row = jdbcTemplate.query(
                """
                SELECT id, user_id, expires_at, revoked_at
                FROM auth_refresh_tokens
                WHERE token_hash = ?
                FOR UPDATE
                """,
                rs -> {
                    if (!rs.next()) {
                        return null;
                    }
                    return Map.of(
                            "id", rs.getLong("id"),
                            "user_id", (UUID) rs.getObject("user_id"),
                            "expires_at", rs.getTimestamp("expires_at").toInstant(),
                            "revoked_at",
                            rs.getTimestamp("revoked_at") == null
                                    ? Boolean.FALSE
                                    : Boolean.TRUE);
                },
                hash);
        if (row == null) {
            throw new BusinessException("INVALID_REFRESH", "Invalid refresh token", HttpStatus.UNAUTHORIZED);
        }
        if (Boolean.TRUE.equals(row.get("revoked_at"))) {
            throw new BusinessException("INVALID_REFRESH", "Refresh token revoked", HttpStatus.UNAUTHORIZED);
        }
        Instant expiresAt = (Instant) row.get("expires_at");
        if (expiresAt.isBefore(Instant.now())) {
            throw new BusinessException("INVALID_REFRESH", "Refresh token expired", HttpStatus.UNAUTHORIZED);
        }
        UUID userId = (UUID) row.get("user_id");
        long oldId = ((Number) row.get("id")).longValue();
        UserEntity user = userMapper.selectById(userId);
        if (user == null || !"ACTIVE".equals(user.getStatus())) {
            throw new BusinessException("USER_DISABLED", "User is not active", HttpStatus.FORBIDDEN);
        }
        AccountEntity account = accountMapper.selectOne(new LambdaQueryWrapper<AccountEntity>()
                .eq(AccountEntity::getUserId, userId)
                .eq(AccountEntity::getAccountType, "SPOT")
                .eq(AccountEntity::getMode, "LOCAL"));
        if (account == null) {
            throw new BusinessException("ACCOUNT_MISSING", "Spot account missing", HttpStatus.INTERNAL_SERVER_ERROR);
        }
        TokenResponse issued = issueTokens(user, account.getId());
        Long newId = jdbcTemplate.query(
                "SELECT id FROM auth_refresh_tokens WHERE token_hash = ?",
                rs -> rs.next() ? rs.getLong(1) : null,
                RefreshTokens.sha256Hex(issued.refreshToken()));
        jdbcTemplate.update(
                """
                UPDATE auth_refresh_tokens
                SET revoked_at = NOW(), replaced_by = ?
                WHERE id = ? AND revoked_at IS NULL
                """,
                newId,
                oldId);
        jdbcTemplate.update(
                "INSERT INTO audit_logs(actor_id, action, resource, result) VALUES (?,?,?,?)",
                userId,
                "USER_TOKEN_REFRESH",
                "users/" + userId,
                "SUCCESS");
        return issued;
    }

    /**
     * Revoke a refresh token. When {@code userId} is present (Bearer), also revokes all active
     * refresh tokens for that user if {@code refreshToken} is blank.
     */
    @Transactional
    public void logout(UUID userId, String refreshTokenPlain) {
        if (refreshTokenPlain != null && !refreshTokenPlain.isBlank()) {
            String hash = RefreshTokens.sha256Hex(refreshTokenPlain.trim());
            int n = jdbcTemplate.update(
                    """
                    UPDATE auth_refresh_tokens
                    SET revoked_at = NOW()
                    WHERE token_hash = ? AND revoked_at IS NULL
                    """,
                    hash);
            UUID actor = userId;
            if (actor == null) {
                UUID fromRow = jdbcTemplate.query(
                        "SELECT user_id FROM auth_refresh_tokens WHERE token_hash = ?",
                        rs -> rs.next() ? (UUID) rs.getObject(1) : null,
                        hash);
                actor = fromRow;
            }
            if (actor != null) {
                jdbcTemplate.update(
                        "INSERT INTO audit_logs(actor_id, action, resource, result, detail) VALUES (?,?,?,?,?)",
                        actor,
                        "USER_LOGOUT",
                        "users/" + actor,
                        "SUCCESS",
                        "revoked=" + n);
            }
            return;
        }
        if (userId == null) {
            throw new BusinessException(
                    "REFRESH_OR_AUTH_REQUIRED",
                    "refreshToken or Bearer auth required",
                    HttpStatus.BAD_REQUEST);
        }
        int n = jdbcTemplate.update(
                """
                UPDATE auth_refresh_tokens
                SET revoked_at = NOW()
                WHERE user_id = ? AND revoked_at IS NULL
                """,
                userId);
        jdbcTemplate.update(
                "INSERT INTO audit_logs(actor_id, action, resource, result, detail) VALUES (?,?,?,?,?)",
                userId,
                "USER_LOGOUT",
                "users/" + userId,
                "SUCCESS",
                "revokedAll=" + n);
    }

    private TokenResponse issueTokens(UserEntity user, UUID spotAccountId) {
        List<String> roles = userMapper.findRoleCodesByUserId(user.getId());
        String access = jwtService.createAccessToken(user.getId(), user.getEmail(), roles);
        String refreshPlain = RefreshTokens.generatePlain();
        Instant refreshExp = Instant.now().plusSeconds(jwtService.refreshTtlSeconds());
        jdbcTemplate.update(
                """
                INSERT INTO auth_refresh_tokens (user_id, token_hash, expires_at)
                VALUES (?, ?, ?)
                """,
                user.getId(),
                RefreshTokens.sha256Hex(refreshPlain),
                Timestamp.from(refreshExp));
        UserProfile profile = new UserProfile(
                user.getId(),
                user.getEmail(),
                user.getDisplayName(),
                user.getStatus(),
                roles,
                spotAccountId,
                mfaService.isEnabled(user.getId()));
        return new TokenResponse(
                access,
                "Bearer",
                jwtService.accessTtlSeconds(),
                refreshPlain,
                jwtService.refreshTtlSeconds(),
                profile);
    }
}
