package com.medconnect.common.messaging;

/** Queue names double as routing keys on the main exchange. */
public final class Queues {
    public static final String EXCHANGE = "clinic.events";
    public static final String DEAD_LETTER_EXCHANGE = "clinic.dlx";

    public static final String VISIT_COMPLETED = "visit.completed";
    public static final String NOTIFICATION = "notification.dispatch";
    public static final String REMINDER_DUE = "reminder.due";
    public static final String REPORT_GENERATE = "report.generate";
    public static final String WHATSAPP_WEBHOOK = "whatsapp.webhook";

    private Queues() {}

    /** Holds a message for the n-th retry delay (1-based), then hands it back to NOTIFICATION. */
    public static String notificationRetry(int n) {
        return "notification.retry." + n;
    }

    public static String deadLetter(String queue) {
        return queue + ".dlq";
    }
}
