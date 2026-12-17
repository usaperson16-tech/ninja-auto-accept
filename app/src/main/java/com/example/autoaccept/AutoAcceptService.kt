package com.example.autoaccept

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlin.math.abs

class AutoAcceptService : AccessibilityService() {

    private class Item(val text: String, val rect: Rect, val node: AccessibilityNodeInfo)

    private var lastClick = 0L
    private val acceptWords = setOf("accept", "accept order", "قبول", "قبول الطلب")
    private val numRegex = Regex("""(\d+(?:\.\d+)?)""")
    private val kmRegex = Regex("""(\d+(?:\.\d+)?)\s*(?:km|كم)""", RegexOption.IGNORE_CASE)

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val prefs = getSharedPreferences("rules", MODE_PRIVATE)
        if (!prefs.getBoolean("enabled", false)) return
        if (System.currentTimeMillis() - lastClick < 3000) return
        val root = rootInActiveWindow ?: return

        val items = ArrayList<Item>()
        collect(root, items)

        // Only act on the order card: needs Accept button + "Pickup distance" label
        val accept = items.firstOrNull { it.text.lowercase().trim() in acceptWords } ?: return
        val pickupLabel = items.firstOrNull { has(it, "pickup distance", "مسافة الاستلام") } ?: return
        val deliveryLabel = items.firstOrNull { has(it, "delivery distance", "مسافة التوصيل") }
        val earnLabel = items.firstOrNull { has(it, "earnings", "الأرباح", "الربح") }

        val kmItems = items.filter { kmRegex.containsMatchIn(it.text) }

        fun kmFor(label: Item?): Double? {
            if (label == null) return null
            kmRegex.find(label.text)?.let { return it.groupValues[1].toDoubleOrNull() }
            val best = kmItems.minByOrNull { abs(it.rect.exactCenterX() - label.rect.exactCenterX()) }
            return best?.let { kmRegex.find(it.text)?.groupValues?.get(1)?.toDoubleOrNull() }
        }

        val pickup = kmFor(pickupLabel)
        val delivery = kmFor(deliveryLabel)

        val pay: Double? = earnLabel?.let { l ->
            items.filter {
                it !== l && it.rect.top >= l.rect.bottom - 5 &&
                    !kmRegex.containsMatchIn(it.text) &&
                    it.text.length < 15 && numRegex.containsMatchIn(it.text)
            }.minByOrNull { it.rect.top }
                ?.let { numRegex.find(it.text)?.groupValues?.get(1)?.toDoubleOrNull() }
        }

        val minPay = prefs.getFloat("minPay", 0f)
        val maxPickup = prefs.getFloat("maxPickup", 99f)
        val maxDelivery = prefs.getFloat("maxDelivery", 999f)

        var ok = true
        if (minPay > 0 && (pay == null || pay < minPay)) ok = false
        if (pickup == null || pickup > maxPickup) ok = false
        if (maxDelivery < 999f && (delivery == null || delivery > maxDelivery)) ok = false

        prefs.edit().putString(
            "last",
            "Pay: $pay SAR | Pickup: $pickup km | Delivery: $delivery km\n" +
                if (ok) "RESULT: ACCEPTED" else "RESULT: skipped (does not match your rules)"
        ).apply()

        if (ok && click(accept.node)) {
            lastClick = System.currentTimeMillis()
        }
    }

    private fun click(node: AccessibilityNodeInfo): Boolean {
        var t: AccessibilityNodeInfo? = node
        while (t != null) {
            if (t.isClickable && t.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
            t = t.parent
        }
        // Fallback: tap the center of the button on screen
        val r = Rect()
        node.getBoundsInScreen(r)
        val path = Path().apply { moveTo(r.exactCenterX(), r.exactCenterY()) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 50))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    private fun collect(n: AccessibilityNodeInfo?, out: MutableList<Item>) {
        if (n == null) return
        val t = (n.text ?: n.contentDescription)?.toString()?.trim()
        if (!t.isNullOrEmpty()) {
            val r = Rect()
            n.getBoundsInScreen(r)
            out.add(Item(normalize(t), r, n))
        }
        for (i in 0 until n.childCount) collect(n.getChild(i), out)
    }

    private fun has(i: Item, vararg keys: String) = keys.any { i.text.contains(it, ignoreCase = true) }

    private fun normalize(s: String): String {
        val sb = StringBuilder()
        for (c in s) {
            sb.append(
                when (c) {
                    in '٠'..'٩' -> '0' + (c - '٠')
                    in '۰'..'۹' -> '0' + (c - '۰')
                    '٫' -> '.'
                    else -> c
                }
            )
        }
        return sb.toString()
    }

    override fun onInterrupt() {}
}
