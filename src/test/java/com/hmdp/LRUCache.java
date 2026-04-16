package com.hmdp;

import java.util.HashMap;
import java.util.Map;

public class LRUCache {
    class DLinkedNode {
        DLinkedNode prev;
        DLinkedNode next;
        int key;
        int value;

        DLinkedNode(){}
        DLinkedNode(int key, int value) {
            this.key = key;
            this.value = value;
        }
    }
    private int capacity;
    private int size;
    private DLinkedNode head;
    private DLinkedNode tail;
    private Map<Integer, DLinkedNode> cache = new HashMap<>();

    LRUCache(int capacity) {
        this.capacity = capacity;
        this.size = 0;
        head = new DLinkedNode();
        tail = new DLinkedNode();
        head.next = tail;
        tail.prev = head;

    }

    int get(int key) {
        //判断map是否存在 key，不存在则返回
        if(cache.get(key) == null) return -1;
        //从 map 取出 node;
        DLinkedNode node = cache.get(key);
        //把对应节点移到头部
        moveToHead(node);
        //返回value;
        return node.value;
    }
    void put(int key, int value) {
        //从map 中查询 node
        DLinkedNode node = cache.get(key);
        //存在，把对应节点移到头部，并更新value
        if(node != null) {
            moveToHead(node);
            node.value = value;
        } else {

            DLinkedNode newNode = new DLinkedNode(key, value);
            // 添加进哈希表
            cache.put(key, newNode);
            // 添加至双向链表的头部
            addToHead(newNode);
            ++size;

            if (size > capacity) {
                // 如果超出容量，删除双向链表的尾部节点
                DLinkedNode tail = removeTail();
                // 删除哈希表中对应的项
                cache.remove(tail.key);
                --size;
            }
        }


    }
    private void addToHead(DLinkedNode node) {
        node.prev = head;
        node.next = head.next;
        head.next.prev = node;
        head.next = node;
    }

    private void removeNode(DLinkedNode node) {
        node.prev.next = node.next;
        node.next.prev = node.prev;
    }

    private void moveToHead(DLinkedNode node) {
        removeNode(node);
        addToHead(node);
    }

    private DLinkedNode removeTail() {
        DLinkedNode res = tail.prev;
        removeNode(res);
        return res;

    }
    Map<Integer,Integer> m = new HashMap<>();
}
