package com.sinscold.newfishing.network;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Клиентское хранилище отладочных маршрутов жуков (номер существа → маршрут); рисует {@code client/BeetlePathDebug}. */
public final class BeetlePaths {
    public static final Map<Integer, BeetlePathPayload> PATHS = new ConcurrentHashMap<>();

    private BeetlePaths() {}
}
