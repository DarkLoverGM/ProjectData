package com.yt.backend.auth;

import com.yt.backend.entity.User;

import java.util.Date;

/** Doc trang thai khoa tu ban ghi User (chi auth-user-service so huu bang users). */
public final class UserBans {

    private UserBans() {}

    public static BanList.Ban activeBan(User user) {
        if (user == null || user.getBannedUntil() == null || !user.getBannedUntil().after(new Date())) return null;
        Date until = user.getBannedUntil();
        return new BanList.Ban(until, !until.before(BanList.PERMANENT), user.getBanReason() == null ? "" : user.getBanReason());
    }
}
