const jwt = require('jsonwebtoken');

// Refresh token chỉ được gửi tới /api/user/* (token-refresh, logout), không đi kèm mọi request
const REFRESH_COOKIE_PATH = '/api/user';

const baseCookie = {
    httpOnly: true,
    sameSite: 'lax',
    // Chạy HTTPS thì đặt COOKIE_SECURE=true trong .env
    secure: process.env.COOKIE_SECURE === 'true',
};

const expiresAtOf = (token) => (jwt.decode(token)?.exp || 0) * 1000;

/**
 * Ghi cả access token (`token`) lẫn refresh token (`refreshToken`) vào cookie.
 * Cookie `token` sống bằng refresh token: access token hết hạn vẫn được gửi lên,
 * server trả 401 TOKEN_EXPIRED để frontend biết mà refresh (thay vì coi như khách).
 */
function setAuthCookies(res, authService, user) {
    const accessToken = authService.generateToken(user);
    const refreshToken = authService.refreshToken(user);
    const accessExpiresAt = expiresAtOf(accessToken);
    const refreshExpiresAt = expiresAtOf(refreshToken);
    const maxAge = Math.max(0, refreshExpiresAt - Date.now());

    res.cookie('token', accessToken, { ...baseCookie, maxAge });
    res.cookie('refreshToken', refreshToken, { ...baseCookie, maxAge, path: REFRESH_COOKIE_PATH });

    return { accessExpiresAt, refreshExpiresAt };
}

function clearAuthCookies(res) {
    res.clearCookie('token', baseCookie);
    res.clearCookie('refreshToken', { ...baseCookie, path: REFRESH_COOKIE_PATH });
}

module.exports = { setAuthCookies, clearAuthCookies, expiresAtOf, baseCookie };
