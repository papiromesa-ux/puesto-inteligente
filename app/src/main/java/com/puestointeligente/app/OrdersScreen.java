package com.puestointeligente.app;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.puestointeligente.app.Models.Order;

import java.util.List;

/** Historial de pedidos: búsqueda, filtros, estadísticas y detalle. */
public class OrdersScreen {
    private final MainActivity host;
    private final Context c;
    private final Store store = Store.get();
    private final Prefs prefs = Prefs.get();

    private final LinearLayout root;
    private final TextView pendingValue;
    private final TextView pendingSub;
    private final TextView todayValue;
    private final TextView todaySub;
    private final LinearLayout chipsBox;
    private final LinearLayout listBox;
    private final EditText search;

    private String query = "";
    private String filter = "all";

    public OrdersScreen(MainActivity host) {
        this.host = host;
        this.c = host;
        root = Ui.column(c);
        root.setLayoutParams(Ui.lpMatch());
        root.setPadding(Ui.dp(c, 12), Ui.dp(c, 10), Ui.dp(c, 12), 0);

        // Encabezado
        LinearLayout titleRow = Ui.row(c);
        LinearLayout titleCol = Ui.column(c);
        TextView title = Ui.text(c, "Pedidos", 24f, Ui.NEON);
        TextView sub = Ui.text(c, "Historial guardado solo en este teléfono", 9.5f, Ui.NEON_DIM);
        titleCol.addView(title);
        titleCol.addView(Ui.space(c, 3));
        titleCol.addView(sub);
        titleRow.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        FrameLayout addBtn = Ui.iconButton(c, "plus", 40, Ui.INK, 0xE6FFFFFF, v -> host.newOrder());
        titleRow.addView(addBtn);
        root.addView(titleRow, Ui.lpMatchWrap());

        root.addView(Ui.space(c, 10));

        // Estadísticas
        LinearLayout statsRow = Ui.row(c);
        statsRow.setGravity(Gravity.TOP);

        GlassView pendingCard = Ui.sheetCard(c);
        pendingCard.setRadius(22);
        pendingCard.setPadding(Ui.dp(c, 14), Ui.dp(c, 12), Ui.dp(c, 12), Ui.dp(c, 12));
        TextView pLabel = Ui.text(c, "POR COBRAR", 9.5f, Ui.INK_MUTE);
        pLabel.setLetterSpacing(0.1f);
        pendingValue = Ui.text(c, "$0.00", 18f, Ui.INK);
        pendingSub = Ui.text(c, "Sin pendientes", 9f, Ui.INK_SOFT);
        pendingCard.addView(pLabel);
        pendingCard.addView(Ui.space(c, 4));
        pendingCard.addView(pendingValue);
        pendingCard.addView(Ui.space(c, 3));
        pendingCard.addView(pendingSub);
        LinearLayout.LayoutParams pclp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        pclp.setMargins(0, 0, Ui.dp(c, 5), 0);
        statsRow.addView(pendingCard, pclp);

        GlassView todayCard = Ui.sheetCard(c);
        todayCard.setRadius(22);
        todayCard.setPadding(Ui.dp(c, 14), Ui.dp(c, 12), Ui.dp(c, 12), Ui.dp(c, 12));
        TextView tLabel = Ui.text(c, "VENDIDO HOY", 9.5f, Ui.INK_MUTE);
        tLabel.setLetterSpacing(0.1f);
        todayValue = Ui.text(c, "$0.00", 18f, Ui.INK);
        todaySub = Ui.text(c, "0 pedidos pagados", 9f, Ui.INK_SOFT);
        todayCard.addView(tLabel);
        todayCard.addView(Ui.space(c, 4));
        todayCard.addView(todayValue);
        todayCard.addView(Ui.space(c, 3));
        todayCard.addView(todaySub);
        LinearLayout.LayoutParams tclp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tclp.setMargins(Ui.dp(c, 5), 0, 0, 0);
        statsRow.addView(todayCard, tclp);
        root.addView(statsRow, Ui.lpMatchWrap());

        root.addView(Ui.space(c, 10));

        // Buscador
        search = Ui.edit(c, "Buscar cliente o nota…", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.setSingleLine(true);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                query = s.toString().trim();
                refreshList();
            }
        });
        root.addView(search, Ui.lpMatchWrap());

        root.addView(Ui.space(c, 8));

        // Filtros
        HorizontalScrollView chipScroll = new HorizontalScrollView(c);
        chipScroll.setHorizontalScrollBarEnabled(false);
        chipScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        chipsBox = Ui.row(c);
        chipsBox.setPadding(Ui.dp(c, 1), Ui.dp(c, 2), Ui.dp(c, 1), Ui.dp(c, 4));
        chipScroll.addView(chipsBox);
        root.addView(chipScroll, Ui.lpMatchWrap());

        // Lista
        ScrollView sv = new ScrollView(c);
        sv.setFillViewport(true);
        sv.setClipToPadding(false);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.setVerticalScrollBarEnabled(false);
        listBox = Ui.column(c);
        listBox.setPadding(0, Ui.dp(c, 4), 0, Ui.dp(c, 14));
        sv.addView(listBox, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        refresh();
    }

    public View view() { return root; }

    public void refresh() {
        long today = Store.startOfToday();
        long now = System.currentTimeMillis() + 1000;
        double pending = store.pendingTotal();
        int pCount = store.pendingCount();
        double soldToday = store.paidTotalBetween(today, now);
        int soldCount = store.paidCountBetween(today, now);

        pendingValue.setText(Ui.money(pending));
        pendingSub.setText(pCount == 0 ? "Todo cobrado ✔" : pCount + (pCount == 1 ? " pedido pendiente" : " pedidos pendientes"));
        todayValue.setText(Ui.money(soldToday));
        todaySub.setText(soldCount + (soldCount == 1 ? " pedido pagado" : " pedidos pagados"));

        // chips
        chipsBox.removeAllViews();
        String[][] filters = {{"all", "Todos"}, {"pending", "Pendientes"}, {"paid", "Pagados"}, {"today", "Hoy"}};
        for (int i = 0; i < filters.length; i++) {
            final String key = filters[i][0];
            TextView chip = Ui.chip(c, filters[i][1], filter.equals(key), v -> {
                filter = key;
                host.vibrate(8);
                refresh();
            });
            LinearLayout.LayoutParams lp = Ui.lpWrap();
            if (i > 0) lp.setMargins(Ui.dp(c, 6), 0, 0, 0);
            chipsBox.addView(chip, lp);
        }
        refreshList();
    }

    private void refreshList() {
        if (listBox == null) return;
        listBox.removeAllViews();
        List<Order> orders = store.listOrders(query, filter);
        if (orders.isEmpty()) {
            GlassView empty = Ui.sheetCard(c);
            empty.setRadius(24);
            empty.setPadding(Ui.dp(c, 18), Ui.dp(c, 24), Ui.dp(c, 18), Ui.dp(c, 24));
            String msg;
            if (!query.isEmpty()) msg = "No encontré pedidos que coincidan con «" + query + "».";
            else if ("pending".equals(filter)) msg = "No tienes pedidos pendientes.\nTodo está cobrado.";
            else if ("paid".equals(filter)) msg = "Todavía no hay pedidos pagados.";
            else if ("today".equals(filter)) msg = "Hoy aún no hay pedidos guardados.\nToca productos y luego «Cobrar».";
            else msg = "Aún no hay pedidos guardados.\nArma un pedido en la pestaña Pedido y toca «Cobrar».";
            empty.addView(Ui.textCenter(c, msg, 11.5f, Ui.INK_SOFT));
            LinearLayout.LayoutParams elp = Ui.lpMatchWrap();
            elp.setMargins(0, Ui.dp(c, 8), 0, 0);
            listBox.addView(empty, elp);
            return;
        }
        for (Order o : orders) {
            View card = orderCard(o);
            LinearLayout.LayoutParams lp = Ui.lpMatchWrap();
            lp.setMargins(0, Ui.dp(c, 5), 0, Ui.dp(c, 5));
            listBox.addView(card, lp);
        }
    }

    private View orderCard(Order o) {
        GlassView card = new GlassView(c);
        card.setRadius(22);
        card.setGlassColors(0xF2F7FFF2, 0xE0D3F4DD);
        card.setInteractive(true);
        card.setPadding(Ui.dp(c, 15), Ui.dp(c, 12), Ui.dp(c, 15), Ui.dp(c, 12));

        LinearLayout col = Ui.column(c);

        LinearLayout top = Ui.row(c);
        String name = o.client == null || o.client.trim().isEmpty() ? "Sin nombre" : o.client.trim();
        TextView client = Ui.text(c, name, 15f, Ui.INK);
        client.setSingleLine(true);
        client.setEllipsize(TextUtils.TruncateAt.END);
        top.addView(client, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(Ui.space(c, 6));
        top.addView(Ui.statusPill(c, o.status));
        col.addView(top, Ui.lpMatchWrap());

        col.addView(Ui.space(c, 4));

        LinearLayout mid = Ui.row(c);
        String when = Ui.dateShort(o.createdAt) + " · #" + o.number();
        if ("pagado".equals(o.status) && o.payment != null && !o.payment.isEmpty()) {
            when += " · " + o.payment;
        }
        TextView meta = Ui.text(c, when, 9f, Ui.INK_MUTE);
        meta.setSingleLine(true);
        meta.setEllipsize(TextUtils.TruncateAt.END);
        mid.addView(meta, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        mid.addView(Ui.space(c, 8));
        TextView total = Ui.text(c, Ui.money(o.total), 17f, Ui.INK);
        mid.addView(total);
        col.addView(mid, Ui.lpMatchWrap());

        if (!o.items.isEmpty()) {
            col.addView(Ui.space(c, 6));
            String summary = Ui.itemsSummary(o, 3);
            TextView items = Ui.text(c, summary, 10f, Ui.INK_SOFT);
            items.setMaxLines(2);
            items.setEllipsize(TextUtils.TruncateAt.END);
            col.addView(items, Ui.lpMatchWrap());
        }
        if (o.note != null && !o.note.trim().isEmpty()) {
            col.addView(Ui.space(c, 4));
            TextView note = Ui.text(c, "Nota: " + o.note.trim(), 9.5f, Ui.INK_MUTE);
            note.setMaxLines(1);
            note.setEllipsize(TextUtils.TruncateAt.END);
            col.addView(note, Ui.lpMatchWrap());
        }

        card.addView(col, Ui.lpMatchWrap());
        card.setOnClickListener(v -> {
            host.vibrate(8);
            host.openOrderDetail(o.id);
        });
        return card;
    }
}
