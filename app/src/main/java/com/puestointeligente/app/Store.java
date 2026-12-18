package com.puestointeligente.app;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import com.puestointeligente.app.Models.Category;
import com.puestointeligente.app.Models.ChatMsg;
import com.puestointeligente.app.Models.Order;
import com.puestointeligente.app.Models.OrderItem;
import com.puestointeligente.app.Models.Photo;
import com.puestointeligente.app.Models.Product;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * Almacén local (SQLite). Todo vive únicamente en el teléfono.
 * Los pedidos guardan nombre/precio del momento de la venta para que el historial no cambie
 * aunque después se edite el catálogo.
 */
public class Store extends SQLiteOpenHelper {
    private static final String DB_NAME = "puesto_inteligente.db";
    private static final int DB_VERSION = 2;
    private static Store instance;

    private final Context appContext;

    private Store(Context c) {
        super(c.getApplicationContext(), DB_NAME, null, DB_VERSION);
        appContext = c.getApplicationContext();
    }

    public static synchronized void init(Context c) {
        if (instance == null) instance = new Store(c);
    }

    public static Store get() {
        if (instance == null) throw new IllegalStateException("Store no inicializado");
        return instance;
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE categories(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "name TEXT NOT NULL," +
                "position INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE TABLE products(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "name TEXT NOT NULL," +
                "price REAL NOT NULL DEFAULT 0," +
                "category_id INTEGER NOT NULL DEFAULT 0," +
                "unit TEXT NOT NULL DEFAULT 'Bandeja'," +
                "icon TEXT NOT NULL DEFAULT 'apple'," +
                "position INTEGER NOT NULL DEFAULT 0," +
                "active INTEGER NOT NULL DEFAULT 1)");
        db.execSQL("CREATE TABLE orders(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "client TEXT NOT NULL DEFAULT ''," +
                "note TEXT NOT NULL DEFAULT ''," +
                "status TEXT NOT NULL DEFAULT 'borrador'," +
                "payment TEXT NOT NULL DEFAULT ''," +
                "total REAL NOT NULL DEFAULT 0," +
                "created_at INTEGER NOT NULL DEFAULT 0," +
                "paid_at INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE TABLE order_items(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "order_id INTEGER NOT NULL," +
                "product_id INTEGER NOT NULL DEFAULT 0," +
                "name TEXT NOT NULL," +
                "unit TEXT NOT NULL DEFAULT ''," +
                "price REAL NOT NULL DEFAULT 0," +
                "qty INTEGER NOT NULL DEFAULT 1)");
        db.execSQL("CREATE INDEX idx_items_order ON order_items(order_id)");
        db.execSQL("CREATE TABLE photos(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "filename TEXT NOT NULL," +
                "caption TEXT NOT NULL DEFAULT ''," +
                "created_at INTEGER NOT NULL DEFAULT 0," +
                "kind TEXT NOT NULL DEFAULT 'photo'," +
                "duration_ms INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE TABLE chat(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "role TEXT NOT NULL," +
                "content TEXT NOT NULL," +
                "created_at INTEGER NOT NULL DEFAULT 0)");
        seedCatalog(db);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // versión 1: fotos privadas
        // versión 2: fotos y videos privados (tipo y duración)
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE photos ADD COLUMN kind TEXT NOT NULL DEFAULT 'photo'");
            db.execSQL("ALTER TABLE photos ADD COLUMN duration_ms INTEGER NOT NULL DEFAULT 0");
        }
    }

    // ------------------------------------------------------------------
    // Catálogo inicial
    // ------------------------------------------------------------------

    private void seedCatalog(SQLiteDatabase db) {
        Object[][] data = {
            {"Manzanas", new String[]{
                "Bandeja de manzana gala de 4|apple",
                "Bandeja de manzana gala de 5|apple",
                "Bandeja de manzana verde|apple",
                "Bandeja de manzana de fungi|apple",
                "Bandeja de manzana de Pink lady|apple",
                "Bandeja de manzana amarilla|apple"}},
            {"Peras", new String[]{
                "Bandeja de pera café|pear",
                "Bandeja de pera forell|pear",
                "Bandeja de pera verde|pear",
                "Bandeja de pera roja|pear",
                "Bandeja de pera asiática|pear"}},
            {"Uvas", new String[]{
                "Bandeja de uva verde|grapes",
                "Bandeja de uva roja|grapes"}},
            {"California", new String[]{
                "Bandeja de California de 2|california",
                "Bandeja de California de 3|california",
                "Bandeja de California de cuatro|california",
                "Bandeja de California de 5|california"}},
            {"Cítricos", new String[]{
                "Bandeja de naranja|orange",
                "Bandeja de mandarina Clementina|orange",
                "Bandeja de mandarina silvestre|orange"}},
            {"Jocotes", new String[]{
                "Bandeja de jocote Corona|plum",
                "Bandeja de jocote ácido|plum",
                "Bandeja de jocote salvadoreño|plum"}},
            {"Fresas", new String[]{
                "Bandeja de fresa normal|strawberry",
                "Bandeja de fresa grande|strawberry",
                "Bolsa de fresa avería|strawberry"}},
            {"Mangos", new String[]{
                "Bandeja de mango maduro|mango",
                "Bandeja de mango verde|mango"}},
            {"Otras frutas", new String[]{
                "Bandeja de ciruela|plum",
                "Bandeja de licha|plum",
                "Bandeja de kiwi|kiwi",
                "Bandeja de guayaba|guava",
                "Bandeja de jícama|jicama"}},
            {"Dulces y otros", new String[]{
                "Bandeja de espumillas|candy",
                "Bandeja de alborotos|candy",
                "Bandeja de gomitas|candy",
                "Bandeja de dulce|candy",
                "Bandeja de semillas|candy",
                "Bandeja de gelatinas|candy",
                "Bandeja de jugos|juice"}}
        };

        for (int ci = 0; ci < data.length; ci++) {
            String catName = (String) data[ci][0];
            String[] products = (String[]) data[ci][1];
            ContentValues cv = new ContentValues();
            cv.put("name", catName);
            cv.put("position", ci);
            long catId = db.insert("categories", null, cv);
            for (int pi = 0; pi < products.length; pi++) {
                String[] parts = products[pi].split("\\|");
                String name = parts[0];
                String icon = parts.length > 1 ? parts[1] : "apple";
                String unit = name.startsWith("Bolsa") ? "Bolsa" : "Bandeja";
                ContentValues pv = new ContentValues();
                pv.put("name", name);
                pv.put("price", 1.00);
                pv.put("category_id", catId);
                pv.put("unit", unit);
                pv.put("icon", icon);
                pv.put("position", pi);
                pv.put("active", 1);
                db.insert("products", null, pv);
            }
        }
    }

    // ------------------------------------------------------------------
    // Categorías
    // ------------------------------------------------------------------

    public synchronized List<Category> categories() {
        List<Category> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT id,name,position FROM categories ORDER BY position,id", null)) {
            while (c.moveToNext()) {
                Category cat = new Category();
                cat.id = c.getLong(0);
                cat.name = c.getString(1);
                cat.position = c.getInt(2);
                out.add(cat);
            }
        }
        return out;
    }

    public synchronized Category category(long id) {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT id,name,position FROM categories WHERE id=?", new String[]{String.valueOf(id)})) {
            if (c.moveToFirst()) {
                Category cat = new Category();
                cat.id = c.getLong(0);
                cat.name = c.getString(1);
                cat.position = c.getInt(2);
                return cat;
            }
        }
        return null;
    }

    public synchronized long addCategory(String name) {
        SQLiteDatabase db = getWritableDatabase();
        int pos = 0;
        try (Cursor c = db.rawQuery("SELECT COALESCE(MAX(position),-1)+1 FROM categories", null)) {
            if (c.moveToFirst()) pos = c.getInt(0);
        }
        ContentValues cv = new ContentValues();
        cv.put("name", name.trim());
        cv.put("position", pos);
        return db.insert("categories", null, cv);
    }

    public synchronized void renameCategory(long id, String name) {
        ContentValues cv = new ContentValues();
        cv.put("name", name.trim());
        getWritableDatabase().update("categories", cv, "id=?", new String[]{String.valueOf(id)});
    }

    public synchronized void moveCategory(long id, int dir) {
        SQLiteDatabase db = getWritableDatabase();
        List<Category> list = categories();
        int idx = -1;
        for (int i = 0; i < list.size(); i++) if (list.get(i).id == id) idx = i;
        int other = idx + dir;
        if (idx < 0 || other < 0 || other >= list.size()) return;
        Category a = list.get(idx), b = list.get(other);
        ContentValues cv = new ContentValues();
        cv.put("position", b.position);
        db.update("categories", cv, "id=?", new String[]{String.valueOf(a.id)});
        cv.put("position", a.position);
        db.update("categories", cv, "id=?", new String[]{String.valueOf(b.id)});
        // si empataron las posiciones, normalizamos
        normalizeCategoryPositions(db);
    }

    private void normalizeCategoryPositions(SQLiteDatabase db) {
        List<Category> list = categories();
        for (int i = 0; i < list.size(); i++) {
            ContentValues cv = new ContentValues();
            cv.put("position", i);
            db.update("categories", cv, "id=?", new String[]{String.valueOf(list.get(i).id)});
        }
    }

    public synchronized int categoryProductCount(long categoryId) {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM products WHERE active=1 AND category_id=?",
                new String[]{String.valueOf(categoryId)})) {
            if (c.moveToFirst()) return c.getInt(0);
        }
        return 0;
    }

    public synchronized boolean deleteCategory(long id) {
        if (categoryProductCount(id) > 0) return false;
        getWritableDatabase().delete("categories", "id=?", new String[]{String.valueOf(id)});
        return true;
    }

    // ------------------------------------------------------------------
    // Productos
    // ------------------------------------------------------------------

    private Product readProduct(Cursor c) {
        Product p = new Product();
        p.id = c.getLong(c.getColumnIndexOrThrow("id"));
        p.name = c.getString(c.getColumnIndexOrThrow("name"));
        p.price = c.getDouble(c.getColumnIndexOrThrow("price"));
        p.categoryId = c.getLong(c.getColumnIndexOrThrow("category_id"));
        p.unit = c.getString(c.getColumnIndexOrThrow("unit"));
        p.icon = c.getString(c.getColumnIndexOrThrow("icon"));
        p.position = c.getInt(c.getColumnIndexOrThrow("position"));
        p.active = c.getInt(c.getColumnIndexOrThrow("active")) == 1;
        return p;
    }

    public synchronized List<Product> productsByCategory(long categoryId) {
        List<Product> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT * FROM products WHERE active=1 AND category_id=? ORDER BY position,id",
                new String[]{String.valueOf(categoryId)})) {
            while (c.moveToNext()) out.add(readProduct(c));
        }
        return out;
    }

    public synchronized List<Product> allActiveProducts() {
        List<Product> out = new ArrayList<>();
        String sql = "SELECT p.* FROM products p LEFT JOIN categories c ON c.id=p.category_id " +
                "WHERE p.active=1 ORDER BY COALESCE(c.position,9999), p.position, p.id";
        try (Cursor c = getReadableDatabase().rawQuery(sql, null)) {
            while (c.moveToNext()) out.add(readProduct(c));
        }
        return out;
    }

    public synchronized Product product(long id) {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT * FROM products WHERE id=?", new String[]{String.valueOf(id)})) {
            if (c.moveToFirst()) return readProduct(c);
        }
        return null;
    }

    public synchronized long addProduct(String name, double price, String unit, long categoryId, String icon) {
        SQLiteDatabase db = getWritableDatabase();
        int pos = 0;
        try (Cursor c = db.rawQuery("SELECT COALESCE(MAX(position),-1)+1 FROM products WHERE category_id=?",
                new String[]{String.valueOf(categoryId)})) {
            if (c.moveToFirst()) pos = c.getInt(0);
        }
        ContentValues cv = new ContentValues();
        cv.put("name", name.trim());
        cv.put("price", price);
        cv.put("unit", unit == null || unit.trim().isEmpty() ? "Bandeja" : unit.trim());
        cv.put("category_id", categoryId);
        cv.put("icon", icon == null ? "apple" : icon);
        cv.put("position", pos);
        cv.put("active", 1);
        return db.insert("products", null, cv);
    }

    public synchronized void updateProduct(long id, String name, double price, String unit, long categoryId, String icon) {
        SQLiteDatabase db = getWritableDatabase();
        Product before = product(id);
        ContentValues cv = new ContentValues();
        cv.put("name", name.trim());
        cv.put("price", price);
        cv.put("unit", unit == null || unit.trim().isEmpty() ? "Bandeja" : unit.trim());
        cv.put("category_id", categoryId);
        cv.put("icon", icon == null ? "apple" : icon);
        if (before != null && before.categoryId != categoryId) {
            // al cambiar de categoría lo mandamos al final de la nueva
            int pos = 0;
            try (Cursor c = db.rawQuery("SELECT COALESCE(MAX(position),-1)+1 FROM products WHERE category_id=?",
                    new String[]{String.valueOf(categoryId)})) {
                if (c.moveToFirst()) pos = c.getInt(0);
            }
            cv.put("position", pos);
        }
        db.update("products", cv, "id=?", new String[]{String.valueOf(id)});
        // los borradores abiertos usan el precio y nombre nuevos; el historial queda intacto
        ContentValues iv = new ContentValues();
        iv.put("name", name.trim());
        iv.put("unit", unit == null || unit.trim().isEmpty() ? "Bandeja" : unit.trim());
        iv.put("price", price);
        db.update("order_items", iv, "product_id=? AND order_id IN (SELECT id FROM orders WHERE status='borrador')",
                new String[]{String.valueOf(id)});
        recalcDrafts(db);
    }

    public synchronized void deleteProduct(long id) {
        ContentValues cv = new ContentValues();
        cv.put("active", 0);
        getWritableDatabase().update("products", cv, "id=?", new String[]{String.valueOf(id)});
    }

    public synchronized void moveProduct(long id, int dir) {
        Product p = product(id);
        if (p == null) return;
        List<Product> list = productsByCategory(p.categoryId);
        int idx = -1;
        for (int i = 0; i < list.size(); i++) if (list.get(i).id == id) idx = i;
        int other = idx + dir;
        if (idx < 0 || other < 0 || other >= list.size()) return;
        SQLiteDatabase db = getWritableDatabase();
        Product a = list.get(idx), b = list.get(other);
        ContentValues cv = new ContentValues();
        cv.put("position", other);
        db.update("products", cv, "id=?", new String[]{String.valueOf(a.id)});
        cv.put("position", idx);
        db.update("products", cv, "id=?", new String[]{String.valueOf(b.id)});
        for (int i = 0; i < list.size(); i++) {
            ContentValues pv = new ContentValues();
            pv.put("position", i);
            db.update("products", pv, "id=?", new String[]{String.valueOf(list.get(i).id)});
        }
    }

    /** Borra el catálogo actual y vuelve a poner los 40 productos de ejemplo. Los pedidos no se tocan. */
    public synchronized void resetCatalog() {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.execSQL("DELETE FROM products");
            db.execSQL("DELETE FROM categories");
            seedCatalog(db);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    // ------------------------------------------------------------------
    // Pedidos y borrador
    // ------------------------------------------------------------------

    private void recalcTotal(SQLiteDatabase db, long orderId) {
        double total = 0;
        try (Cursor c = db.rawQuery("SELECT COALESCE(SUM(price*qty),0) FROM order_items WHERE order_id=?",
                new String[]{String.valueOf(orderId)})) {
            if (c.moveToFirst()) total = c.getDouble(0);
        }
        ContentValues cv = new ContentValues();
        cv.put("total", total);
        db.update("orders", cv, "id=?", new String[]{String.valueOf(orderId)});
    }

    private void recalcDrafts(SQLiteDatabase db) {
        List<Long> ids = new ArrayList<>();
        try (Cursor c = db.rawQuery("SELECT id FROM orders WHERE status='borrador'", null)) {
            while (c.moveToNext()) ids.add(c.getLong(0));
        }
        for (long id : ids) recalcTotal(db, id);
    }

    public synchronized Order createDraft() {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("client", "");
        cv.put("note", "");
        cv.put("status", "borrador");
        cv.put("payment", "");
        cv.put("total", 0);
        cv.put("created_at", System.currentTimeMillis());
        cv.put("paid_at", 0);
        long id = db.insert("orders", null, cv);
        return getOrder(id);
    }

    /** Devuelve el pedido borrador actual; si no existe lo crea y lo recuerda en Prefs. */
    public synchronized Order getOrCreateDraft() {
        Prefs prefs = Prefs.get();
        long id = prefs.draftOrderId();
        if (id > 0) {
            Order o = getOrder(id);
            if (o != null && "borrador".equals(o.status)) return o;
        }
        Order o = createDraft();
        prefs.setDraftOrderId(o.id);
        return o;
    }

    public synchronized Order getOrder(long id) {
        SQLiteDatabase db = getReadableDatabase();
        Order o = null;
        try (Cursor c = db.rawQuery("SELECT * FROM orders WHERE id=?", new String[]{String.valueOf(id)})) {
            if (c.moveToFirst()) {
                o = new Order();
                o.id = c.getLong(c.getColumnIndexOrThrow("id"));
                o.client = c.getString(c.getColumnIndexOrThrow("client"));
                o.note = c.getString(c.getColumnIndexOrThrow("note"));
                o.status = c.getString(c.getColumnIndexOrThrow("status"));
                o.payment = c.getString(c.getColumnIndexOrThrow("payment"));
                o.total = c.getDouble(c.getColumnIndexOrThrow("total"));
                o.createdAt = c.getLong(c.getColumnIndexOrThrow("created_at"));
                o.paidAt = c.getLong(c.getColumnIndexOrThrow("paid_at"));
            }
        }
        if (o != null) o.items.addAll(items(o.id));
        return o;
    }

    public synchronized List<OrderItem> items(long orderId) {
        List<OrderItem> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT * FROM order_items WHERE order_id=? ORDER BY id", new String[]{String.valueOf(orderId)})) {
            while (c.moveToNext()) {
                OrderItem it = new OrderItem();
                it.id = c.getLong(c.getColumnIndexOrThrow("id"));
                it.orderId = c.getLong(c.getColumnIndexOrThrow("order_id"));
                it.productId = c.getLong(c.getColumnIndexOrThrow("product_id"));
                it.name = c.getString(c.getColumnIndexOrThrow("name"));
                it.unit = c.getString(c.getColumnIndexOrThrow("unit"));
                it.price = c.getDouble(c.getColumnIndexOrThrow("price"));
                it.qty = c.getInt(c.getColumnIndexOrThrow("qty"));
                out.add(it);
            }
        }
        return out;
    }

    public synchronized int draftQty(long orderId, long productId) {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT qty FROM order_items WHERE order_id=? AND product_id=?",
                new String[]{String.valueOf(orderId), String.valueOf(productId)})) {
            if (c.moveToFirst()) return c.getInt(0);
        }
        return 0;
    }

    /** Suma (o resta si delta es negativo) unidades de un producto al pedido. Devuelve la cantidad final. */
    public synchronized int addItem(long orderId, long productId, int delta) {
        SQLiteDatabase db = getWritableDatabase();
        int current = draftQty(orderId, productId);
        int next = Math.max(0, current + delta);
        if (next == 0) {
            db.delete("order_items", "order_id=? AND product_id=?",
                    new String[]{String.valueOf(orderId), String.valueOf(productId)});
        } else if (current > 0) {
            ContentValues cv = new ContentValues();
            cv.put("qty", next);
            db.update("order_items", cv, "order_id=? AND product_id=?",
                    new String[]{String.valueOf(orderId), String.valueOf(productId)});
        } else {
            Product p = product(productId);
            if (p == null) return 0;
            ContentValues cv = new ContentValues();
            cv.put("order_id", orderId);
            cv.put("product_id", productId);
            cv.put("name", p.name);
            cv.put("unit", p.unit);
            cv.put("price", p.price);
            cv.put("qty", next);
            db.insert("order_items", null, cv);
        }
        recalcTotal(db, orderId);
        return next;
    }

    /** Fija una cantidad exacta para una línea (usado en la hoja del pedido). */
    public synchronized void setItemQty(long orderId, long itemId, int qty) {
        SQLiteDatabase db = getWritableDatabase();
        if (qty <= 0) {
            db.delete("order_items", "id=?", new String[]{String.valueOf(itemId)});
        } else {
            ContentValues cv = new ContentValues();
            cv.put("qty", qty);
            db.update("order_items", cv, "id=?", new String[]{String.valueOf(itemId)});
        }
        recalcTotal(db, orderId);
    }

    /** Suma delta a una línea concreta del pedido (también sirve para líneas libres de la calculadora). */
    public synchronized int changeItemQty(long orderId, long itemId, int delta) {
        SQLiteDatabase db = getWritableDatabase();
        int current = 0;
        try (Cursor c = db.rawQuery("SELECT qty FROM order_items WHERE id=? AND order_id=?",
                new String[]{String.valueOf(itemId), String.valueOf(orderId)})) {
            if (c.moveToFirst()) current = c.getInt(0);
        }
        if (current == 0) return 0;
        int next = Math.max(0, current + delta);
        if (next == 0) {
            db.delete("order_items", "id=?", new String[]{String.valueOf(itemId)});
        } else {
            ContentValues cv = new ContentValues();
            cv.put("qty", next);
            db.update("order_items", cv, "id=?", new String[]{String.valueOf(itemId)});
        }
        recalcTotal(db, orderId);
        return next;
    }

    /** Agrega una línea libre (calculadora con precio propio). product_id=0 para no mezclarla con el catálogo. */
    public synchronized void addCustomItem(long orderId, String name, String unit, double price, int qty) {
        if (qty <= 0 || price < 0) return;
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("order_id", orderId);
        cv.put("product_id", 0);
        cv.put("name", name == null || name.trim().isEmpty() ? "Venta" : name.trim());
        cv.put("unit", unit == null ? "" : unit);
        cv.put("price", price);
        cv.put("qty", qty);
        db.insert("order_items", null, cv);
        recalcTotal(db, orderId);
    }

    public synchronized void removeProductFromOrder(long orderId, long productId) {
        getWritableDatabase().delete("order_items", "order_id=? AND product_id=?",
                new String[]{String.valueOf(orderId), String.valueOf(productId)});
        recalcTotal(getWritableDatabase(), orderId);
    }

    public synchronized void clearItems(long orderId) {
        SQLiteDatabase db = getWritableDatabase();
        db.delete("order_items", "order_id=?", new String[]{String.valueOf(orderId)});
        recalcTotal(db, orderId);
    }

    public synchronized void updateDraftInfo(long orderId, String client, String note) {
        ContentValues cv = new ContentValues();
        cv.put("client", client == null ? "" : client.trim());
        cv.put("note", note == null ? "" : note.trim());
        getWritableDatabase().update("orders", cv, "id=?", new String[]{String.valueOf(orderId)});
    }

    /** Guarda el pedido como pendiente o pagado. */
    public synchronized void saveOrder(long orderId, String client, String note, String payment, String status) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("client", client == null ? "" : client.trim());
        cv.put("note", note == null ? "" : note.trim());
        cv.put("payment", payment == null ? "" : payment.trim());
        cv.put("status", status);
        cv.put("paid_at", "pagado".equals(status) ? System.currentTimeMillis() : 0L);
        db.update("orders", cv, "id=?", new String[]{String.valueOf(orderId)});
        recalcTotal(db, orderId);
    }

    public synchronized void markPaid(long orderId, String payment) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("status", "pagado");
        cv.put("payment", payment == null || payment.isEmpty() ? "Efectivo" : payment);
        cv.put("paid_at", System.currentTimeMillis());
        db.update("orders", cv, "id=?", new String[]{String.valueOf(orderId)});
    }

    public synchronized void reopenAsDraft(long orderId) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("status", "borrador");
        cv.put("paid_at", 0);
        db.update("orders", cv, "id=?", new String[]{String.valueOf(orderId)});
    }

    public synchronized void setDraftClient(long orderId, String client, String note) {
        updateDraftInfo(orderId, client, note);
    }

    public synchronized void deleteOrder(long orderId) {
        SQLiteDatabase db = getWritableDatabase();
        db.delete("order_items", "order_id=?", new String[]{String.valueOf(orderId)});
        db.delete("orders", "id=?", new String[]{String.valueOf(orderId)});
    }

    /** Copia un pedido como nuevo borrador (para "Repetir pedido"). */
    public synchronized void copyOrderToDraft(long sourceOrderId, long draftId) {
        SQLiteDatabase db = getWritableDatabase();
        db.delete("order_items", "order_id=?", new String[]{String.valueOf(draftId)});
        Order src = getOrder(sourceOrderId);
        if (src == null) return;
        ContentValues ov = new ContentValues();
        ov.put("client", src.client);
        ov.put("note", src.note);
        ov.put("payment", "");
        ov.put("total", 0);
        ov.put("status", "borrador");
        ov.put("paid_at", 0);
        db.update("orders", ov, "id=?", new String[]{String.valueOf(draftId)});
        for (OrderItem it : src.items) {
            Product p = product(it.productId);
            ContentValues cv = new ContentValues();
            cv.put("order_id", draftId);
            cv.put("product_id", it.productId);
            if (p != null && p.active) {
                cv.put("name", p.name);
                cv.put("unit", p.unit);
                cv.put("price", p.price);
            } else {
                cv.put("name", it.name);
                cv.put("unit", it.unit);
                cv.put("price", it.price);
            }
            cv.put("qty", it.qty);
            db.insert("order_items", null, cv);
        }
        recalcTotal(db, draftId);
    }

    public synchronized List<Order> listOrders(String query, String filter) {
        SQLiteDatabase db = getReadableDatabase();
        StringBuilder sql = new StringBuilder("SELECT * FROM orders WHERE status!='borrador'");
        List<String> args = new ArrayList<>();
        if (query != null && !query.trim().isEmpty()) {
            sql.append(" AND (client LIKE ? OR note LIKE ?)");
            String q = "%" + query.trim() + "%";
            args.add(q);
            args.add(q);
        }
        if ("pending".equals(filter)) sql.append(" AND status='pendiente'");
        else if ("paid".equals(filter)) sql.append(" AND status='pagado'");
        else if ("today".equals(filter)) {
            sql.append(" AND created_at>=?");
            args.add(String.valueOf(startOfToday()));
        }
        sql.append(" ORDER BY created_at DESC, id DESC");
        List<Order> out = new ArrayList<>();
        try (Cursor c = db.rawQuery(sql.toString(), args.toArray(new String[0]))) {
            while (c.moveToNext()) {
                Order o = new Order();
                o.id = c.getLong(c.getColumnIndexOrThrow("id"));
                o.client = c.getString(c.getColumnIndexOrThrow("client"));
                o.note = c.getString(c.getColumnIndexOrThrow("note"));
                o.status = c.getString(c.getColumnIndexOrThrow("status"));
                o.payment = c.getString(c.getColumnIndexOrThrow("payment"));
                o.total = c.getDouble(c.getColumnIndexOrThrow("total"));
                o.createdAt = c.getLong(c.getColumnIndexOrThrow("created_at"));
                o.paidAt = c.getLong(c.getColumnIndexOrThrow("paid_at"));
                out.add(o);
            }
        }
        for (Order o : out) o.items.addAll(items(o.id));
        return out;
    }

    public synchronized List<String> recentClients(int limit) {
        List<String> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT client, MAX(id) AS mid FROM orders WHERE client!='' AND status!='borrador' " +
                        "GROUP BY client ORDER BY mid DESC LIMIT " + limit, null)) {
            while (c.moveToNext()) out.add(c.getString(0));
        }
        return out;
    }

    public synchronized double pendingTotal() {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT COALESCE(SUM(total),0) FROM orders WHERE status='pendiente'", null)) {
            if (c.moveToFirst()) return c.getDouble(0);
        }
        return 0;
    }

    public synchronized int pendingCount() {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM orders WHERE status='pendiente'", null)) {
            if (c.moveToFirst()) return c.getInt(0);
        }
        return 0;
    }

    public synchronized double paidTotalBetween(long start, long end) {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT COALESCE(SUM(total),0) FROM orders WHERE status='pagado' AND paid_at>=? AND paid_at<?",
                new String[]{String.valueOf(start), String.valueOf(end)})) {
            if (c.moveToFirst()) return c.getDouble(0);
        }
        return 0;
    }

    public synchronized int paidCountBetween(long start, long end) {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM orders WHERE status='pagado' AND paid_at>=? AND paid_at<?",
                new String[]{String.valueOf(start), String.valueOf(end)})) {
            if (c.moveToFirst()) return c.getInt(0);
        }
        return 0;
    }

    public synchronized double clientPaidTotal(String name) {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT COALESCE(SUM(total),0) FROM orders WHERE status='pagado' AND client LIKE ?",
                new String[]{"%" + name + "%"})) {
            if (c.moveToFirst()) return c.getDouble(0);
        }
        return 0;
    }

    public synchronized double clientPendingTotal(String name) {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT COALESCE(SUM(total),0) FROM orders WHERE status='pendiente' AND client LIKE ?",
                new String[]{"%" + name + "%"})) {
            if (c.moveToFirst()) return c.getDouble(0);
        }
        return 0;
    }

    public synchronized List<Order> ordersByClient(String name, int limit) {
        List<Order> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT id FROM orders WHERE status!='borrador' AND client LIKE ? ORDER BY created_at DESC, id DESC LIMIT " + limit,
                new String[]{"%" + name + "%"})) {
            while (c.moveToNext()) {
                Order o = getOrder(c.getLong(0));
                if (o != null) out.add(o);
            }
        }
        return out;
    }

    public static long startOfToday() {
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return cal.getTimeInMillis();
    }

    // ------------------------------------------------------------------
    // Fotos privadas (los archivos viven solo en el almacenamiento interno, ver PhotoStore)
    // ------------------------------------------------------------------

    public synchronized Photo addPhoto(String filename, String caption) {
        return addPhoto(filename, caption, "photo", 0);
    }

    public synchronized Photo addPhoto(String filename, String caption, String kind, long durationMs) {
        long now = System.currentTimeMillis();
        String k = "video".equals(kind) ? "video" : "photo";
        ContentValues cv = new ContentValues();
        cv.put("filename", filename);
        cv.put("caption", caption == null ? "" : caption);
        cv.put("created_at", now);
        cv.put("kind", k);
        cv.put("duration_ms", Math.max(0, durationMs));
        long id = getWritableDatabase().insert("photos", null, cv);
        if (id == -1) return null;
        Photo p = new Photo();
        p.id = id;
        p.filename = filename;
        p.caption = caption == null ? "" : caption;
        p.createdAt = now;
        p.kind = k;
        p.durationMs = Math.max(0, durationMs);
        return p;
    }

    private Photo readPhoto(Cursor c) {
        Photo p = new Photo();
        p.id = c.getLong(c.getColumnIndexOrThrow("id"));
        p.filename = c.getString(c.getColumnIndexOrThrow("filename"));
        p.caption = c.getString(c.getColumnIndexOrThrow("caption"));
        p.createdAt = c.getLong(c.getColumnIndexOrThrow("created_at"));
        int ki = c.getColumnIndex("kind");
        String k = ki >= 0 ? c.getString(ki) : "photo";
        p.kind = "video".equals(k) ? "video" : "photo";
        int di = c.getColumnIndex("duration_ms");
        p.durationMs = di >= 0 ? c.getLong(di) : 0;
        return p;
    }

    public synchronized List<Photo> photos() {
        List<Photo> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT * FROM photos ORDER BY created_at DESC, id DESC", null)) {
            while (c.moveToNext()) {
                out.add(readPhoto(c));
            }
        }
        return out;
    }

    public synchronized Photo photo(long id) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT * FROM photos WHERE id=?",
                new String[]{String.valueOf(id)})) {
            if (c.moveToFirst()) {
                return readPhoto(c);
            }
        }
        return null;
    }

    public synchronized void deletePhotoRow(long id) {
        getWritableDatabase().delete("photos", "id=?", new String[]{String.valueOf(id)});
    }

    // ------------------------------------------------------------------
    // Chat del asistente
    // ------------------------------------------------------------------

    public synchronized void addChat(String role, String content) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("role", role);
        cv.put("content", content);
        cv.put("created_at", System.currentTimeMillis());
        db.insert("chat", null, cv);
        // conservamos solo los últimos 120 mensajes
        db.execSQL("DELETE FROM chat WHERE id NOT IN (SELECT id FROM chat ORDER BY id DESC LIMIT 120)");
    }

    public synchronized List<ChatMsg> chatHistory() {
        List<ChatMsg> out = new ArrayList<>();
        String sql = "SELECT * FROM (SELECT * FROM chat ORDER BY id DESC LIMIT 60) ORDER BY id ASC";
        try (Cursor c = getReadableDatabase().rawQuery(sql, null)) {
            while (c.moveToNext()) {
                ChatMsg m = new ChatMsg();
                m.id = c.getLong(c.getColumnIndexOrThrow("id"));
                m.role = c.getString(c.getColumnIndexOrThrow("role"));
                m.content = c.getString(c.getColumnIndexOrThrow("content"));
                m.createdAt = c.getLong(c.getColumnIndexOrThrow("created_at"));
                out.add(m);
            }
        }
        return out;
    }

    public synchronized void clearChat() {
        getWritableDatabase().delete("chat", null, null);
    }

    public Context context() { return appContext; }
}
