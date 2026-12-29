package com.mnjlabs.zoheret.service;

import com.mnjlabs.zoheret.domain.NotificationType;
import com.mnjlabs.zoheret.domain.UiLanguage;

/** Texts shown on the lock screen, so they never contain names, phones or addresses. */
final class PushTexts {
    private PushTexts() {
    }

    record Text(String title, String body) {
    }

    static Text of(NotificationType type, UiLanguage language) {
        return switch (language) {
            case HE -> switch (type) {
                case NEW_REQUEST -> new Text("בקשה חדשה ✨", "מישהו מחפש אותך לניקיון. לחצי לפרטים");
                case REQUEST_ACCEPTED -> new Text("הבקשה אושרה 🎉", "אפשר ליצור קשר – הטלפון מחכה באפליקציה");
                case REQUEST_DECLINED -> new Text("הבקשה לא אושרה", "יש עוד מנקות פנויות – אפשר לחפש שוב");
                case BOOKING_CANCELLED -> new Text("ניקיון בוטל", "לחיצה לפרטים");
            };
            case RU -> switch (type) {
                case NEW_REQUEST -> new Text("Новый запрос ✨", "Вас ищут для уборки. Нажмите, чтобы посмотреть");
                case REQUEST_ACCEPTED -> new Text("Запрос принят 🎉", "Телефон уже в приложении – можно связаться");
                case REQUEST_DECLINED -> new Text("Запрос отклонён", "Есть и другие свободные помощницы");
                case BOOKING_CANCELLED -> new Text("Уборка отменена", "Нажмите, чтобы посмотреть");
            };
            case EN -> switch (type) {
                case NEW_REQUEST -> new Text("New request ✨", "Someone would like you to clean. Tap for details");
                case REQUEST_ACCEPTED -> new Text("Request accepted 🎉", "The phone number is waiting in the app");
                case REQUEST_DECLINED -> new Text("Request declined", "Other cleaning ladies are available");
                case BOOKING_CANCELLED -> new Text("Cleaning cancelled", "Tap for details");
            };
        };
    }
}
