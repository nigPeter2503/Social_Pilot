package com.socialpilot.app.data.report;
/** Typed producer failures are user-visible states, not permission inferred from absent numbers. */
public final class ReportAccessException extends RuntimeException {
    public enum Code { PERMISSION_REQUIRED, SOURCE_UNAVAILABLE, STORAGE_UNAVAILABLE, STALE_CONTEXT }
    public final Code code;
    public ReportAccessException(Code code){super(java.util.Objects.requireNonNull(code).name());this.code=code;}
}
