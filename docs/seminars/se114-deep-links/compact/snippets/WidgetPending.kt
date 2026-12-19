views.setOnClickPendingIntent(
    row,
    WidgetRoute(
        "schedule", dateText(entry.start)
    ).pendingIntent(context)
)
