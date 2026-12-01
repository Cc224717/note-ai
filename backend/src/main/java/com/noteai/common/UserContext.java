package com.noteai.common;

import com.noteai.entity.User;

public final class UserContext {
    private static final ThreadLocal<User> HOLDER = new ThreadLocal<>();

    private UserContext() {}

    public static void set(User user) {
        HOLDER.set(user);
    }

    public static User get() {
        return HOLDER.get();
    }

    public static void clear() {
        HOLDER.remove();
    }
}
