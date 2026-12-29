package com.changjiu.elderlauncher;

import static com.changjiu.elderlauncher.HomeState.*;
import static com.changjiu.elderlauncher.HomeState.Role.*;

public class HomeStateTest {
    static void check(HomeState expected, Role role, Boolean resolvesHere) {
        HomeState actual = evaluate(role, resolvesHere);
        if (actual != expected) throw new AssertionError(role + "/" + resolvesHere + ": " + actual);
    }
    public static void main(String[] args) {
        check(DEFAULT, HELD, true);
        check(OTHER, NOT_HELD, false);
        check(CONFLICT, HELD, false);
        check(CONFLICT, NOT_HELD, true);
        check(UNKNOWN, HELD, null);
        check(OTHER, NOT_HELD, null);
        check(DEFAULT, UNSUPPORTED, true);
        check(OTHER, UNSUPPORTED, false);
        check(UNKNOWN, UNSUPPORTED, null);
        check(UNKNOWN, ERROR, true);
        check(UNKNOWN, ERROR, false);
        System.out.println("HomeState: 11 cases passed");
    }
}
