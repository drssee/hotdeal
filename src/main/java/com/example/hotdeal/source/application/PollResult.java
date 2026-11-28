package com.example.hotdeal.source.application;

import com.example.hotdeal.source.domain.PollFailure;

/**
 * 폴링 시도 1회 결과.
 *
 * @param failure     실패했을 때만 값이 있다
 * @param newPostCount 저장한 새 글 수 (복구 중 막혀도 받은 페이지 글은 저장된다)
 */
public record PollResult(Status status, PollFailure failure, int newPostCount) {

    public enum Status {
        /** 요청까지 해서 성공. */
        SUCCEEDED,
        /** 요청했거나 하려 했으나 실패 → 백오프 반영. */
        FAILED,
        /** 다른 서버(또는 이 서버의 이전 실행)가 락을 잡고 있어 건너뜀. */
        SKIPPED_LOCKED,
        /** 락을 잡고 다시 보니 이미 폴링됐거나 꺼진 소스. 요청하지 않음. */
        SKIPPED_NOT_DUE
    }

    static PollResult succeeded(int newPostCount) {
        return new PollResult(Status.SUCCEEDED, null, newPostCount);
    }

    static PollResult failed(PollFailure failure) {
        return failed(failure, 0);
    }

    /** 누락 복구 중 막혀 받은 페이지까지만 저장한 경우. */
    static PollResult failed(PollFailure failure, int newPostCount) {
        return new PollResult(Status.FAILED, failure, newPostCount);
    }

    static PollResult skippedLocked() {
        return new PollResult(Status.SKIPPED_LOCKED, null, 0);
    }

    static PollResult skippedNotDue() {
        return new PollResult(Status.SKIPPED_NOT_DUE, null, 0);
    }
}
