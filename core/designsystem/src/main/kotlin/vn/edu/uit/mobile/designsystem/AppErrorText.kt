package vn.edu.uit.mobile.designsystem

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import vn.edu.uit.mobile.common.AppError
import vn.edu.uit.mobile.core.designsystem.R
import vn.edu.uit.mobile.model.PortalType

@Composable
fun AppError.text(): String = text(LocalContext.current)

fun AppError.text(context: Context): String = when (this) {
    AppError.SessionExpired -> context.getString(R.string.error_expired)
    AppError.NetworkOffline -> context.getString(R.string.error_offline)
    is AppError.ValidationError -> message
    is AppError.PortalUnavailable -> {
        val service = when (portal) {
            PortalType.MOODLE -> R.string.service_moodle
            PortalType.DAA -> R.string.service_daa
            PortalType.UIT_PORTAL -> R.string.service_portal
        }
        val message = if (code == "invalidresponse") R.string.error_response else R.string.error_service
        context.getString(message, context.getString(service))
    }
}
