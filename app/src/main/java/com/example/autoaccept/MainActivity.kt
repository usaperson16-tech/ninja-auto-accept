package com.example.autoaccept

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.widget.*

class MainActivity : Activity() {
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("rules", MODE_PRIVATE)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 96, 48, 48)
        }

        fun label(t: String) = TextView(this).apply { text = t; setPadding(0, 32, 0, 0) }
        fun field(key: String, def: Float) = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setText(prefs.getFloat(key, def).toString())
        }

        val minPay = field("minPay", 0f)
        val maxPickup = field("maxPickup", 3f)
        val maxDelivery = field("maxDelivery", 999f)
        val enabled = Switch(this).apply {
            text = "Auto accept ON"
            isChecked = prefs.getBoolean("enabled", false)
        }

        val settings = Button(this).apply {
            text = "Step 1: Enable Accessibility"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }
        val save = Button(this).apply {
            text = "Step 2: Save"
            setOnClickListener {
                prefs.edit()
                    .putFloat("minPay", minPay.text.toString().toFloatOrNull() ?: 0f)
                    .putFloat("maxPickup", maxPickup.text.toString().toFloatOrNull() ?: 99f)
                    .putFloat("maxDelivery", maxDelivery.text.toString().toFloatOrNull() ?: 999f)
                    .putBoolean("enabled", enabled.isChecked)
                    .apply()
                Toast.makeText(this@MainActivity, "Saved", Toast.LENGTH_SHORT).show()
            }
        }
        status = TextView(this).apply { setPadding(0, 48, 0, 0) }

        layout.addView(settings)
        layout.addView(label("Max PICKUP distance (km) - accept only if restaurant is this close"))
        layout.addView(maxPickup)
        layout.addView(label("Max DELIVERY distance (km) - 999 = ignore"))
        layout.addView(maxDelivery)
        layout.addView(label("Minimum earnings (SAR) - 0 = ignore"))
        layout.addView(minPay)
        layout.addView(enabled)
        layout.addView(save)
        layout.addView(status)

        setContentView(ScrollView(this).apply { addView(layout) })
    }

    override fun onResume() {
        super.onResume()
        val last = getSharedPreferences("rules", MODE_PRIVATE)
            .getString("last", "Last order read: nothing yet")
        status.text = "Last order read by the app:\n$last"
    }
}
