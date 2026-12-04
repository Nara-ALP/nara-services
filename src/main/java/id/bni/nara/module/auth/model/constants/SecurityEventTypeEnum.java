package id.bni.nara.module.auth.model.constants;

public enum SecurityEventTypeEnum {
    LOGIN_SUCCESS,
    LOGIN_FAILED,
    LOGIN_BIOMETRIC,
    BIOMETRIC_ENROLLED,
    PIN_VERIFIED,
    PIN_FAILED,
    PIN_LOCKED,
    REFRESH_REPLAY_DETECTED,
    LOGOUT
}
