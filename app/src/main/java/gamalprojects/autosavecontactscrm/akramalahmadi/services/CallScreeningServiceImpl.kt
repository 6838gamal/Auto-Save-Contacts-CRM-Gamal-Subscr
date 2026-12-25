package gamalsolutions.gamalprojects.autosavecontactscrm.services

import android.telecom.Call
import android.telecom.CallScreeningService
import android.util.Log
import gamalsolutions.gamalprojects.autosavecontactscrm.data.ContactRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class CallScreeningServiceImpl : CallScreeningService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onScreenCall(callDetails: Call.Details) {
        try {
            val number = callDetails.handle?.schemeSpecificPart
            val isIncoming = callDetails.callDirection == Call.Details.DIRECTION_INCOMING

            Log.d(TAG, "📞 مكالمة واردة: $number (incoming=$isIncoming)")

            if (!number.isNullOrBlank() && isIncoming) {
                serviceScope.launch {
                    try {
                        ContactRepository.saveIncomingNumber(
                            context = applicationContext,
                            phoneNumber = number,
                            source = "call"
                        )
                        Log.d(TAG, "✅ تم حفظ الرقم: $number")
                    } catch (e: Exception) {
                        Log.e(TAG, "❌ فشل حفظ الرقم: ${e.message}", e)
                    }
                }
            }

            respondToCall(callDetails, CallResponse.Builder().build())

        } catch (e: Exception) {
            Log.e(TAG, "❌ خطأ في onScreenCall: ${e.message}", e)
            respondToCall(callDetails, CallResponse.Builder().build())
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    companion object {
        private const val TAG = "CallScreeningService"
    }
}
