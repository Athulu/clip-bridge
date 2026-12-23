package pl.clipbridge.app

import androidx.annotation.StringRes
import pl.clipbridge.app.engine.ErrorCode

/** Opis błędu dla użytkownika. */
@get:StringRes
val ErrorCode.message: Int
    get() = when (this) {
        ErrorCode.INVALID_URL -> R.string.error_invalid_url
        ErrorCode.UNSUPPORTED_URL -> R.string.error_unsupported_url
        ErrorCode.LOGIN_REQUIRED -> R.string.error_login_required
        ErrorCode.GEO_BLOCKED -> R.string.error_geo_blocked
        ErrorCode.UNAVAILABLE -> R.string.error_unavailable
        ErrorCode.NO_VIDEO -> R.string.error_no_video
        ErrorCode.LIVE_STREAM -> R.string.error_live_stream
        ErrorCode.DRM_PROTECTED -> R.string.error_drm_protected
        ErrorCode.TOO_LARGE -> R.string.error_too_large
        ErrorCode.RATE_LIMITED -> R.string.error_rate_limited
        ErrorCode.NETWORK -> R.string.error_network
        ErrorCode.NO_SPACE -> R.string.error_no_space
        ErrorCode.SERVICE_CHANGED -> R.string.error_service_changed
        ErrorCode.CONVERSION_FAILED -> R.string.error_conversion_failed
        ErrorCode.UNKNOWN -> R.string.error_unknown
    }
