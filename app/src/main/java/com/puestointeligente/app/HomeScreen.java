package com.puestointeligente.app;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Space;
import android.widget.TextView;

import com.puestointeligente.app.Models.Category;
import com.puestointeligente.app.Models.Order;
import com.puestointeligente.app.Models.Product;

import java.util.ArrayList;
import java.util.List;

/** Pantalla de venta: catálogo táctil con total instantáneo y barra de cobro. */
public class HomeScreen {
    private final MainActivity host;
    private final Context c;
    private final Prefs prefs = Prefs.get();
    private final Store store = Store.get();

    private final LinearLayout root;
    private final TextView brandTitle;
    private final TextView brandSub;
    private final LinearLayout chipsBox;
    private final LinearLayout productsBox;
    private final ScrollView scroll;
    private final TextView cartCount;
    private final TextView cartTotal;
    private final TextView cartClient;
    private final TextView cobrarBtn;

    private long selectedCategory = 0;

    public HomeScreen(MainActivity host) {
        this.host = host;
        this.c = host;
        root = Ui.column(c);
        root.setLayoutParams(Ui.lpMatch());
        root.setPadding(Ui.dp(c, 12), Ui.dp(c, 8), Ui.dp(c, 12), 0);

        // ---------- Encabezado de vidrio ----------
        GlassView header = new GlassView(c);
        header.setRadius(26);
        header.setGlassColors(0xF4F7FFF2, 0xE0D7F6E0);
        header.setPadding(Ui.dp(c, 14), Ui.dp(c, 12), Ui.dp(c, 10), Ui.dp(c, 12));
        LinearLayout hrow = Ui.row(c);

        FrameLayout logo = new FrameLayout(c);
        GradientDrawable logoBg = new GradientDrawable();
        logoBg.setShape(GradientDrawable.OVAL);
        logoBg.setColor(0xFF0B5A3C);
        logo.setBackground(logoBg);
        GlyphView logoGlyph = new GlyphView(c, "bag", 24, Ui.NEON);
        logo.addView(logoGlyph, new FrameLayout.LayoutParams(Ui.dp(c, 24), Ui.dp(c, 24), Gravity.CENTER));
        hrow.addView(logo, Ui.lp(Ui.dp(c, 44), Ui.dp(c, 44)));

        LinearLayout brandCol = Ui.column(c);
        brandSub = Ui.text(c, "TU PUESTO", 9f, Ui.INK_MUTE);
        brandSub.setLetterSpacing(0.14f);
        brandTitle = Ui.text(c, prefs.appName(), 20f, Ui.INK);
        brandTitle.setEllipsize(TextUtils.TruncateAt.END);
        brandTitle.setMaxLines(1);
        brandCol.addView(brandSub);
        brandCol.addView(Ui.space(c, 3));
        brandCol.addView(brandTitle);
        LinearLayout.LayoutParams bclp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        bclp.setMargins(Ui.dp(c, 10), 0, Ui.dp(c, 6), 0);
        hrow.addView(brandCol, bclp);

        FrameLayout voiceBtn = Ui.iconButton(c, "mic", 42, Ui.INK, 0xCCFFFFFF, v -> {
            host.vibrate(10);
            host.openVoiceAssistant();
        });
        hrow.addView(voiceBtn);
        hrow.addView(Ui.space(c, 6));
        FrameLayout lockBtn = Ui.iconButton(c, prefs.lockEnabled() ? "lock" : "unlock", 42, Ui.INK, 0xCCFFFFFF, v -> {
            host.vibrate(10);
            host.lockNow();
        });
        hrow.addView(lockBtn);
        header.addView(hrow, Ui.lpMatchWrap());
        root.addView(header, Ui.lpMatchWrap());

        // ---------- Acceso a la calculadora ----------
        GlassView calcBar = new GlassView(c);
        calcBar.setRadius(22);
        calcBar.setGlassColors(Ui.GLASS_DARK_TOP, Ui.GLASS_DARK_BOTTOM);
        calcBar.setInteractive(true);
        calcBar.setPadding(Ui.dp(c, 16), Ui.dp(c, 11), Ui.dp(c, 14), Ui.dp(c, 11));
        LinearLayout calcRow = Ui.row(c);
        calcRow.addView(new GlyphView(c, "calc", 25, Ui.NEON), Ui.lp(Ui.dp(c, 25), Ui.dp(c, 25)));
        LinearLayout calcTexts = Ui.column(c);
        TextView calcTitle = Ui.text(c, "Calculadora", 14.5f, Ui.NEON);
        TextView calcSub = Ui.text(c, "Sumas, restas, multiplicar y dividir", 10f, Ui.NEON_DIM);
        calcSub.setSingleLine(true);
        calcSub.setEllipsize(TextUtils.TruncateAt.END);
        calcTexts.addView(calcTitle);
        calcTexts.addView(Ui.space(c, 2));
        calcTexts.addView(calcSub);
        LinearLayout.LayoutParams ctlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        ctlp.setMargins(Ui.dp(c, 10), 0, Ui.dp(c, 8), 0);
        calcRow.addView(calcTexts, ctlp);
        calcRow.addView(new GlyphView(c, "chevron_right", 18, Ui.NEON), Ui.lp(Ui.dp(c, 18), Ui.dp(c, 18)));
        calcBar.addView(calcRow, Ui.lpMatchWrap());
        calcBar.setOnClickListener(v -> {
            host.vibrate(12);
            host.navigate("calculator");
        });
        LinearLayout.LayoutParams calbLp = Ui.lpMatchWrap();
        calbLp.setMargins(0, Ui.dp(c, 8), 0, 0);
        root.addView(calcBar, calbLp);

        // ---------- Chips de categorías ----------
        HorizontalScrollView chipScroll = new HorizontalScrollView(c);
        chipScroll.setHorizontalScrollBarEnabled(false);
        chipScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        chipScroll.setClipToPadding(false);
        chipsBox = Ui.row(c);
        chipsBox.setPadding(Ui.dp(c, 2), Ui.dp(c, 8), Ui.dp(c, 2), Ui.dp(c, 4));
        chipScroll.addView(chipsBox);
        root.addView(chipScroll, Ui.lpMatchWrap());

        // ---------- Catálogo ----------
        scroll = new ScrollView(c);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setVerticalScrollBarEnabled(false);
        productsBox = Ui.column(c);
        productsBox.setPadding(0, Ui.dp(c, 2), 0, Ui.dp(c, 18));
        scroll.addView(productsBox, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // ---------- Barra del pedido actual ----------
        GlassView cartBar = new GlassView(c);
        cartBar.setRadius(28);
        cartBar.setGlassColors(Ui.GLASS_DARK_TOP, Ui.GLASS_DARK_BOTTOM);
        cartBar.setInteractive(true);
        cartBar.setPadding(Ui.dp(c, 16), Ui.dp(c, 11), Ui.dp(c, 10), Ui.dp(c, 11));
        LinearLayout crow = Ui.row(c);
        LinearLayout cartLeft = Ui.column(c);
        cartCount = Ui.text(c, "PEDIDO ACTUAL", 9.5f, Ui.NEON_DIM);
        cartCount.setLetterSpacing(0.1f);
        cartCount.setSingleLine(true);
        cartCount.setEllipsize(TextUtils.TruncateAt.END);
        cartTotal = Ui.text(c, "$0.00", 22f, Ui.NEON);
        cartClient = Ui.text(c, "Sin cliente · toca para agregar", 10.5f, Ui.NEON_DIM);
        cartClient.setSingleLine(true);
        cartClient.setEllipsize(TextUtils.TruncateAt.END);
        cartLeft.addView(cartCount);
        cartLeft.addView(Ui.space(c, 2));
        cartLeft.addView(cartTotal);
        cartLeft.addView(Ui.space(c, 2));
        cartLeft.addView(cartClient);
        crow.addView(cartLeft, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        cobrarBtn = Ui.textCenter(c, "Cobrar", 15f, Ui.INK);
        cobrarBtn.setPadding(Ui.dp(c, 20), Ui.dp(c, 15), Ui.dp(c, 20), Ui.dp(c, 15));
        cobrarBtn.setGravity(Gravity.CENTER);
        cobrarBtn.setMinHeight(Ui.dp(c, 52));
        cobrarBtn.setBackground(Ui.ripple(Ui.gradient(new int[]{0xFFD8FFAE, 0xFF9CFF66, 0xFF77EC48}, 100,
                1.2f, 0xCCFFFFFF, c, android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM), 0x5506150F));
        cobrarBtn.setElevation(Ui.dp(c, 2));
        cobrarBtn.setOnClickListener(v -> {
            host.vibrate(14);
            host.doCheckout();
        });
        crow.addView(cobrarBtn);
        cartBar.addView(crow, Ui.lpMatchWrap());
        cartBar.setOnClickListener(v -> {
            host.vibrate(8);
            host.showOrderSheet();
        });
        LinearLayout.LayoutParams cblp = Ui.lpMatchWrap();
        cblp.setMargins(0, Ui.dp(c, 4), 0, Ui.dp(c, 4));
        root.addView(cartBar, cblp);

        refresh();
    }

    public View view() { return root; }

    public void refresh() {
        if (prefs.appName() != null) brandTitle.setText(prefs.appName());
        List<Category> cats = store.categories();
        List<Product> all = store.allActiveProducts();
        boolean found = selectedCategory == 0;
        for (Category cat : cats) if (cat.id == selectedCategory) found = true;
        if (!found) selectedCategory = 0;

        Order draft = store.getOrCreateDraft();

        // chips
        chipsBox.removeAllViews();
        TextView allChip = Ui.chip(c, "Todas", selectedCategory == 0, v -> selectCategory(0));
        chipsBox.addView(allChip);
        for (Category cat : cats) {
            TextView chip = Ui.chip(c, cat.name, selectedCategory == cat.id, v -> selectCategory(cat.id));
            LinearLayout.LayoutParams lp = Ui.lpWrap();
            lp.setMargins(Ui.dp(c, 6), 0, 0, 0);
            chipsBox.addView(chip, lp);
        }

        // productos agrupados por categoría
        List<Product> visible = new ArrayList<>();
        for (Product p : all) if (selectedCategory == 0 || p.categoryId == selectedCategory) visible.add(p);

        productsBox.removeAllViews();
        if (visible.isEmpty()) {
            GlassView empty = Ui.sheetCard(c);
            TextView tv = Ui.textCenter(c, "No hay productos en esta sección.\nAgrégalos desde Ajustes → Catálogo.", 11.5f, Ui.INK_SOFT);
            empty.addView(tv);
            LinearLayout.LayoutParams elp = Ui.lpMatchWrap();
            elp.setMargins(0, Ui.dp(c, 14), 0, 0);
            productsBox.addView(empty, elp);
        } else {
            if (selectedCategory == 0) {
                Category lastCat = null;
                int index = 0;
                List<Product> list = visible;
                while (index < list.size()) {
                    Product first = list.get(index);
                    Category cat = findCategory(cats, first.categoryId);
                    LinearLayout row = Ui.row(c);
                    row.setGravity(Gravity.TOP);
                    Product left = list.get(index++);
                    Product right = null;
                    if (index < list.size() && list.get(index).categoryId == first.categoryId) {
                        right = list.get(index++);
                    }
                    addCardToRow(row, left, store.draftQty(draft.id, left.id));
                    addCardToRow(row, right, right == null ? 0 : store.draftQty(draft.id, right.id));
                    String title = cat == null ? "Otros" : cat.name;
                    if (lastCat == null || lastCat.id != first.categoryId) {
                        productsBox.addView(sectionHeader(title, countIn(list, first.categoryId)), Ui.lpMatchWrap());
                        lastCat = cat;
                    }
                    productsBox.addView(row, Ui.lpMatchWrap());
                }
            } else {
                Category cat = findCategory(cats, selectedCategory);
                productsBox.addView(sectionHeader(cat == null ? "Productos" : cat.name, visible.size()), Ui.lpMatchWrap());
                for (int i = 0; i < visible.size(); i += 2) {
                    LinearLayout row = Ui.row(c);
                    row.setGravity(Gravity.TOP);
                    Product left = visible.get(i);
                    Product right = i + 1 < visible.size() ? visible.get(i + 1) : null;
                    addCardToRow(row, left, store.draftQty(draft.id, left.id));
                    addCardToRow(row, right, right == null ? 0 : store.draftQty(draft.id, right.id));
                    productsBox.addView(row, Ui.lpMatchWrap());
                }
            }
        }

        // barra del pedido
        draft = store.getOrCreateDraft();
        int count = draft.itemCount();
        String client = draft.client == null ? "" : draft.client.trim();
        String note = draft.note == null ? "" : draft.note.trim();
        String head = client.isEmpty() ? "PEDIDO ACTUAL" : "PEDIDO DE " + client.toUpperCase();
        cartCount.setText(head + " · " + (count == 0 ? "VACÍO"
                : count + (count == 1 ? " ARTÍCULO" : " ARTÍCULOS")));
        cartTotal.setText(Ui.money(draft.total));
        if (!note.isEmpty()) {
            cartClient.setText(note);
        } else if (client.isEmpty()) {
            cartClient.setText("Sin cliente · toca para agregar");
        } else {
            cartClient.setText("Toca para ver o cambiar el pedido");
        }
    }

    private void selectCategory(long id) {
        selectedCategory = id;
        host.vibrate(8);
        scroll.scrollTo(0, 0);
        refresh();
    }

    private Category findCategory(List<Category> cats, long id) {
        for (Category cat : cats) if (cat.id == id) return cat;
        return null;
    }

    private int countIn(List<Product> list, long categoryId) {
        int n = 0;
        for (Product p : list) if (p.categoryId == categoryId) n++;
        return n;
    }

    private View sectionHeader(String title, int count) {
        LinearLayout row = Ui.row(c);
        row.setPadding(Ui.dp(c, 6), Ui.dp(c, 13), Ui.dp(c, 6), Ui.dp(c, 3));
        TextView tv = Ui.text(c, title, 15f, Ui.NEON);
        row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView ct = Ui.text(c, String.valueOf(count), 10.5f, Ui.INK);
        ct.setPadding(Ui.dp(c, 10), Ui.dp(c, 4), Ui.dp(c, 10), Ui.dp(c, 4));
        ct.setBackground(Ui.pill(0xCCFFFFFF, 1, 0x88FFFFFF, c));
        row.addView(ct);
        return row;
    }

    private void addCardToRow(LinearLayout row, Product p, int qty) {
        if (p == null) {
            Space s = new Space(c);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, 1, 1f);
            slp.setMargins(Ui.dp(c, 5), 0, Ui.dp(c, 5), 0);
            row.addView(s, slp);
            return;
        }
        View card = productCard(p, qty);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(Ui.dp(c, 5), Ui.dp(c, 5), Ui.dp(c, 5), Ui.dp(c, 5));
        row.addView(card, lp);
    }

    private View productCard(Product p, int qty) {
        GlassView card = new GlassView(c);
        card.setRadius(22);
        card.setGlassColors(0xF2F7FFF2, 0xE0D3F4DD);
        card.setInteractive(true);
        card.setPadding(Ui.dp(c, 12), Ui.dp(c, 11), Ui.dp(c, 12), Ui.dp(c, 11));

        FrameLayout wrap = new FrameLayout(c);
        LinearLayout col = Ui.column(c);
        wrap.addView(col, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        FrameLayout iconWrap = new FrameLayout(c);
        android.graphics.drawable.GradientDrawable iconBg = new android.graphics.drawable.GradientDrawable();
        iconBg.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        iconBg.setColor(0xB3FFFFFF);
        iconBg.setStroke(Ui.dp(c, 0.8f), 0x55FFFFFF);
        iconWrap.setBackground(iconBg);
        String icon = p.icon == null || p.icon.isEmpty() ? GlyphView.iconForCategory(categoryName(p.categoryId)) : p.icon;
        GlyphView glyph = new GlyphView(c, icon, 26, Ui.INK);
        iconWrap.addView(glyph, new FrameLayout.LayoutParams(Ui.dp(c, 26), Ui.dp(c, 26), Gravity.CENTER));
        col.addView(iconWrap, Ui.lp(Ui.dp(c, 42), Ui.dp(c, 42)));

        col.addView(Ui.space(c, 7));
        TextView name = Ui.text(c, p.name, 12.5f, Ui.INK);
        name.setMaxLines(2);
        name.setEllipsize(TextUtils.TruncateAt.END);
        name.setLineSpacing(0, 1.02f);
        name.setMinHeight(Ui.dp(c, 38));
        col.addView(name, Ui.lpMatchWrap());

        col.addView(Ui.space(c, 5));
        LinearLayout priceRow = Ui.row(c);
        TextView price = Ui.text(c, Ui.money(p.price) + " · " + p.unit, 10.5f, Ui.INK_SOFT);
        price.setSingleLine(true);
        price.setEllipsize(TextUtils.TruncateAt.END);
        priceRow.addView(price, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        col.addView(priceRow, Ui.lpMatchWrap());

        if (qty > 0) {
            TextView badge = Ui.textCenter(c, "− " + qty, 11.5f, Ui.INK);
            badge.setPadding(Ui.dp(c, 10), Ui.dp(c, 6), Ui.dp(c, 10), Ui.dp(c, 6));
            badge.setMinWidth(Ui.dp(c, 42));
            badge.setMinHeight(Ui.dp(c, 36));
            badge.setBackground(Ui.ripple(Ui.gradient(new int[]{0xFFD9FFAF, 0xFF9CFF66}, 100, 1f, 0xCCFFFFFF, c,
                    android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM), 0x5506150F));
            badge.setElevation(Ui.dp(c, 2));
            badge.setOnClickListener(v -> {
                host.vibrate(12);
                Order d = store.getOrCreateDraft();
                store.addItem(d.id, p.id, -1);
                card.rippleCenter();
                refresh();
            });
            FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END);
            wrap.addView(badge, blp);
        }

        card.addView(wrap, Ui.lpMatchWrap());
        card.setOnClickListener(v -> {
            host.vibrate(10);
            Order d = store.getOrCreateDraft();
            store.addItem(d.id, p.id, 1);
            card.rippleCenter();
            refresh();
        });
        card.setOnLongClickListener(v -> {
            host.vibrate(16);
            Order d = store.getOrCreateDraft();
            int cur = store.draftQty(d.id, p.id);
            if (cur > 0) {
                store.addItem(d.id, p.id, -1);
                refresh();
            } else {
                host.toast("Toca la tarjeta para agregar " + p.name);
            }
            return true;
        });
        return card;
    }

    private String categoryName(long categoryId) {
        Category cat = store.category(categoryId);
        return cat == null ? "" : cat.name;
    }
}
