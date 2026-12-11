package com.yt.backend.internal;

import com.yt.backend.auth.BanList;
import org.springframework.stereotype.Component;

import java.util.Map;

/** Nap danh sach tai khoan bi khoa tu auth-user-service qua internal API (cho BanList cua cac service khac). */
@Component
public class InternalBanLoader implements BanList.RemoteBanLoader {

    private final InternalEventClient internal;

    public InternalBanLoader(InternalEventClient internal) {
        this.internal = internal;
    }

    @Override
    public Map<String, Long> fetchBannedUsers() {
        return internal.fetchBannedUsers();
    }
}
