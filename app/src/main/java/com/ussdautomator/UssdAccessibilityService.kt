package com.ussdautomator

import android.accessibilityservice.AccessibilityService
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Watches the system phone/USSD dialog while a [UssdSession] is active,
 * types the next programmed reply, and taps Send / OK.
 */
class UssdAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || !UssdSession.isActive) return
        if (!UssdSession.recentlyDialed()) return

        val type = event.eventType
        if (type != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            type != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED &&
            type != AccessibilityEvent.TYPE_WINDOWS_CHANGED
        ) {
            return
        }

        val pkg = event.packageName?.toString()
        if (pkg != null && !isLikelyUssdPackage(pkg) && !looksLikeUssdEvent(event)) {
            return
        }

        val root = rootInActiveWindow ?: event.source ?: return
        try {
            handleTree(root)
        } catch (t: Throwable) {
            UssdSession.fail(t.message ?: t.javaClass.simpleName)
        }
    }

    private fun handleTree(root: AccessibilityNodeInfo) {
        val phase = UssdSession.snapshot().phase
        val visibleText = collectVisibleText(root)

        when (phase) {
            UssdSession.Phase.DIALING,
            UssdSession.Phase.WAITING_FOR_PROMPT,
            -> {
                val reply = UssdSession.peekNextReply() ?: return
                val input = findEditable(root)
                if (input == null) {
                    if (visibleText.isNotBlank()) UssdSession.updateCapturedText(visibleText)
                    return
                }
                val typed = setNodeText(input, reply)
                if (!typed) {
                    UssdSession.fail("Could not type into the USSD input field.")
                    return
                }
                val clicked = clickSend(root)
                if (!clicked) {
                    // Some firmwares accept the value after SET_TEXT + IME enter;
                    // still try a generic positive button by position.
                    if (!clickPositiveFallback(root)) {
                        UssdSession.fail("Typed «$reply» but could not find a Send/OK button.")
                        return
                    }
                }
                val more = UssdSession.remainingCount() > 1
                UssdSession.onReplySent(
                    reply = reply,
                    filledMessage = "SENT:$reply",
                    nextWaitingMessage = "NEXT",
                    waitingForResult = !more,
                )
            }

            UssdSession.Phase.WAITING_FOR_RESULT -> {
                if (visibleText.isNotBlank()) {
                    UssdSession.updateCapturedText(visibleText)
                }
                val input = findEditable(root)
                // A follow-up prompt with an input means the menu continued;
                // if no replies remain, treat current text as the final message
                // when there is no input, or when only OK/Cancel is present.
                if (input == null && visibleText.isNotBlank()) {
                    UssdSession.onFinalResponse(visibleText, "DONE")
                }
            }

            else -> Unit
        }
    }

    private fun setNodeText(node: AccessibilityNodeInfo, text: String): Boolean {
        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle()
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        val ok = node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        if (ok) return true
        // Fallback used on a few OEM dialogs that ignore SET_TEXT.
        return try {
            val clip = android.content.ClipData.newPlainText("ussd", text)
            val cm = getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                as android.content.ClipboardManager
            cm.setPrimaryClip(clip)
            node.performAction(AccessibilityNodeInfo.ACTION_PASTE)
        } catch (_: Exception) {
            false
        }
    }

    private fun clickSend(root: AccessibilityNodeInfo): Boolean {
        for (label in SEND_LABELS) {
            val nodes = root.findAccessibilityNodeInfosByText(label) ?: continue
            for (n in nodes) {
                try {
                    val nodeText = (n.text?.toString() ?: "") + " " + (n.contentDescription?.toString() ?: "")
                    if (isCancelLabel(nodeText)) continue
                    if (clickClickable(n)) return true
                } finally {
                    try {
                        n.recycle()
                    } catch (_: Exception) {
                    }
                }
            }
        }
        return false
    }

    private fun clickPositiveFallback(root: AccessibilityNodeInfo): Boolean {
        val buttons = mutableListOf<AccessibilityNodeInfo>()
        collectClickables(root, buttons)
        val positives = buttons.filter { n ->
            val t = ((n.text?.toString() ?: "") + " " + (n.contentDescription?.toString() ?: "")).trim()
            t.isEmpty() || !isCancelLabel(t)
        }
        // Prefer the last clickable (often the right/positive action on LTR layouts;
        // on RTL Samsung/Xiaomi the Send button is still frequently last in the tree).
        val ordered = positives.reversed()
        for (n in ordered) {
            if (clickClickable(n)) return true
        }
        return false
    }

    private fun clickClickable(node: AccessibilityNodeInfo): Boolean {
        var current: AccessibilityNodeInfo? = node
        var depth = 0
        while (current != null && depth < 8) {
            if (current.isClickable || current.isEnabled && isButtonClass(current)) {
                if (current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
            }
            val parent = current.parent
            if (current !== node) {
                try {
                    current.recycle()
                } catch (_: Exception) {
                }
            }
            current = parent
            depth++
        }
        return false
    }

    private fun findEditable(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isEditable) return node
        val cls = node.className?.toString().orEmpty()
        if (cls.contains("EditText", ignoreCase = true) && node.isEnabled) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findEditable(child)
            if (found != null) return found
        }
        return node.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
    }

    private fun collectClickables(node: AccessibilityNodeInfo, out: MutableList<AccessibilityNodeInfo>) {
        val cls = node.className?.toString().orEmpty()
        if (node.isClickable && (isButtonClass(node) || cls.contains("TextView") || cls.contains("Button") || cls.contains("Image"))) {
            out.add(node)
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collectClickables(child, out)
        }
    }

    private fun collectVisibleText(node: AccessibilityNodeInfo): String {
        val parts = LinkedHashSet<String>()
        fun walk(n: AccessibilityNodeInfo) {
            val t = n.text?.toString()?.trim().orEmpty()
            if (t.isNotEmpty() && !n.isEditable) parts.add(t)
            val d = n.contentDescription?.toString()?.trim().orEmpty()
            if (d.isNotEmpty() && d !in parts && !n.isClickable) parts.add(d)
            for (i in 0 until n.childCount) {
                val c = n.getChild(i) ?: continue
                walk(c)
            }
        }
        walk(node)
        // Drop obvious chrome / button labels from the captured response.
        val filtered = parts.filter { line ->
            val s = line.trim()
            s.isNotEmpty() &&
                !SEND_LABELS.any { it.equals(s, ignoreCase = true) } &&
                !isCancelLabel(s) &&
                s.length > 1
        }
        return filtered.joinToString("\n")
    }

    private fun looksLikeUssdEvent(event: AccessibilityEvent): Boolean {
        val cls = event.className?.toString().orEmpty()
        if (cls.contains("AlertDialog", ignoreCase = true) ||
            cls.contains("USSD", ignoreCase = true) ||
            cls.contains("MMI", ignoreCase = true)
        ) {
            return true
        }
        val texts = event.text?.joinToString(" ").orEmpty()
        return texts.contains("USSD", ignoreCase = true) ||
            texts.contains("MMI", ignoreCase = true)
    }

    companion object {
        @Volatile
        var instance: UssdAccessibilityService? = null
            private set

        val SEND_LABELS = listOf(
            "ارسال",
            "Send",
            "SEND",
            "OK",
            "Ok",
            "ok",
            "تأیید",
            "تایید",
            "تاييد",
            "بله",
            "إرسال",
            "حسناً",
            "حسنا",
            "Tamam",
            "Gönder",
            "Enviar",
            "Envoyer",
            "Senden",
            "Отправить",
            "ОК",
            "发送",
            "傳送",
            "确定",
            "確定",
            "전송",
            "보내기",
            "확인",
            "送信",
            "Call",
            "تماس",
        )

        private val CANCEL_LABELS = listOf(
            "cancel", "لغو", "انصراف", "بستن", "close", "dismiss",
            "cancelar", "annuler", "abbrechen", "отмена", "إلغاء",
            "取消", "닫기", "취소", "キャンセル", "hayır", "خير", "نه",
        )

        fun isCancelLabel(text: String): Boolean {
            val s = text.trim().lowercase()
            return CANCEL_LABELS.any { s == it || s.contains(it) }
        }

        fun isButtonClass(node: AccessibilityNodeInfo): Boolean {
            val cls = node.className?.toString().orEmpty()
            return cls.contains("Button") || cls.contains("ImageButton") || cls.endsWith("Button")
        }

        /**
         * Packages that commonly host the MMI / USSD dialog on AOSP and OEM skins.
         */
        fun isLikelyUssdPackage(pkg: String): Boolean {
            val p = pkg.lowercase()
            if (p == "android" || p.startsWith("com.android.phone") ||
                p == "com.android.systemui" ||
                p == "com.android.incallui" ||
                p == "com.android.server.telecom" ||
                p == "com.android.dialer" ||
                p == "com.google.android.dialer" ||
                p == "com.android.mms" ||
                p.contains("telephony") ||
                p.contains("incallui") ||
                p.contains("dialer")
            ) return true
            // Samsung
            if (p.startsWith("com.samsung") || p.startsWith("com.sec.android") ||
                p == "com.sec.android.app.popupuireceiver"
            ) return true
            // Xiaomi / MIUI / HyperOS
            if (p.startsWith("com.miui") || p.startsWith("com.xiaomi") ||
                p.startsWith("com.android.mms")
            ) return true
            // Huawei / Honor / Oppo / Vivo / Realme / Transsion
            if (p.startsWith("com.huawei") || p.startsWith("com.hihonor") ||
                p.startsWith("com.coloros") || p.startsWith("com.oplus") ||
                p.startsWith("com.vivo") || p.startsWith("com.realme") ||
                p.startsWith("com.qti") || p.startsWith("org.codeaurora") ||
                p.startsWith("com.qualcomm")
            ) return true
            return false
        }
    }
}
