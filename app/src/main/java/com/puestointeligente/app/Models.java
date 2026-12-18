package com.puestointeligente.app;

import java.util.ArrayList;
import java.util.List;

/** Modelos sencillos de la app. */
public final class Models {
    private Models() {}

    public static class Category {
        public long id;
        public String name;
        public int position;
    }

    public static class Product {
        public long id;
        public String name;
        public double price;
        public long categoryId;
        public String unit;
        public String icon;
        public int position;
        public boolean active = true;
    }

    public static class OrderItem {
        public long id;
        public long orderId;
        public long productId;
        public String name;
        public String unit;
        public double price;
        public int qty;

        public double subtotal() { return price * qty; }
    }

    public static class Order {
        public long id;
        public String client = "";
        public String note = "";
        public String status = "borrador";
        public String payment = "";
        public double total;
        public long createdAt;
        public long paidAt;
        public final List<OrderItem> items = new ArrayList<>();

        public int itemCount() {
            int n = 0;
            for (OrderItem it : items) n += it.qty;
            return n;
        }

        public String number() { return String.format(java.util.Locale.US, "%04d", id); }
    }

    public static class Photo {
        public long id;
        public String filename;
        public String caption;
        public long createdAt;
        public String kind = "photo"; // "photo" o "video"
        public long durationMs;

        public boolean isVideo() { return "video".equals(kind); }
    }

    public static class ChatMsg {
        public long id;
        public String role;
        public String content;
        public long createdAt;
    }
}
