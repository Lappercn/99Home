package com.changjiu.elderlauncher;

/** Only system signals count. Accessibility and overlay grants are unrelated. */
enum HomeState {
    DEFAULT("已确认：长久老人桌面是系统默认桌面"),
    OTHER("尚未设为默认桌面，请在系统中选择长久老人桌面"),
    CONFLICT("系统角色和主页键指向不一致，请重新选择默认桌面并测试主页键"),
    UNKNOWN("暂时无法核实默认桌面，请解锁后在系统设置中检查");

    enum Role { HELD, NOT_HELD, UNSUPPORTED, ERROR }

    final String message;
    HomeState(String message) { this.message = message; }

    static HomeState evaluate(Role role, Boolean resolvesHere) {
        if (role == Role.ERROR) return UNKNOWN;
        if (resolvesHere == null) return role == Role.NOT_HELD ? OTHER : UNKNOWN;
        if (role != Role.UNSUPPORTED && (role == Role.HELD) != resolvesHere) {
            return CONFLICT;
        }
        return resolvesHere ? DEFAULT : OTHER;
    }
}
