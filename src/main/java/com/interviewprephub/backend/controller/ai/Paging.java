package com.interviewprephub.backend.controller.ai;

final class Paging {

    static final int MAX_SIZE = 50;

    private Paging() {
    }

    static int page(int page) {
        return Math.max(0, page);
    }

    static int size(int size) {
        return Math.min(MAX_SIZE, Math.max(1, size));
    }
}
