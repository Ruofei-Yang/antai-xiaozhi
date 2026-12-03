package com.antai.xiaozhi.common;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * 进程内有界 LRU 缓存。
 *
 * 承接：解析结果、文案结果、请求幂等、链接限流之外的“可丢”数据都放这里；
 * 下游：业务 Service 只把它当 Map 用，不持久化，重启即清空。
 *
 * 为什么要上限：缓存是加速手段，不是数据源。无上限的 Map 会随着用户输入一直涨，
 * 最终把堆吃满；这里超过 maxSize 自动淘汰最久未用的条目。
 */
public final class BoundedCache<K, V> {

    private final Map<K, V> map;

    /** 构造时必须给出上限，0 或负数直接拒绝。 */
    public BoundedCache(int maxSize) {
        if (maxSize <= 0) {
            throw new IllegalArgumentException("maxSize must be positive");
        }
        // accessOrder=true：get/put 都会把条目移到队尾，队头就是最久未用。
        this.map = Collections.synchronizedMap(new LinkedHashMap<>(16, 0.75f, true) {
            /** 超过 maxSize 时删掉队头（最久未使用）。 */
            @Override
            protected boolean removeEldestEntry(Map.Entry<K, V> eldest) {
                return size() > maxSize;
            }
        });
    }

    /** 读缓存；命中会把它移到最近使用端。 */
    public V get(K key) {
        return map.get(key);
    }

    /** 写缓存；超过上限自动淘汰最久未用的条目。 */
    public void put(K key, V value) {
        map.put(key, value);
    }

    /** 缓存未命中时加载并写入；加锁保证同一个 key 只加载一次。 */
    public V computeIfAbsent(K key, Function<K, V> loader) {
        synchronized (map) {
            V value = map.get(key);
            if (value != null) {
                return value;
            }
            V loaded = loader.apply(key);
            if (loaded != null) {
                map.put(key, loaded);
            }
            return loaded;
        }
    }

    /** 主动失效：房源字段变化后由业务层调用。 */
    public void remove(K key) {
        map.remove(key);
    }

    /** 当前条目数，用于排查/日志，不参与业务判断。 */
    public int size() {
        return map.size();
    }

    /** 清空全部缓存。 */
    public void clear() {
        map.clear();
    }
}