package com.rossweather.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver

abstract class RossWidgetReceiver : GlanceAppWidgetReceiver() {
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetUpdater.schedule(context)
    }
    // Quando non resta nessun widget, il worker periodico si ferma da solo al giro successivo.
}

class CurrentWidgetReceiver : RossWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CurrentWidget()
}

class ReliabilityWidgetReceiver : RossWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ReliabilityWidget()
}

class HoursWidgetReceiver : RossWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = HoursWidget()
}
