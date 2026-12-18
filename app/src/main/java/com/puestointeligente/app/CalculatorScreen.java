package com.puestointeligente.app;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.puestointeligente.app.Models.Order;
import com.puestointeligente.app.Models.Product;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Calculadora del puesto: cuenta bandejas o bolsas por precio (productos del catálogo o libres),
 * muestra el total y pasa la cuenta al pedido actual.
 */
public class CalculatorScreen {
    private final MainActivity host;
    private final Context c;
    private final Prefs prefs = Prefs.get();
    private final Store store = Store.get();

    private static class Line {
        long productId; // >0 solo si es un producto del catálogo a su precio actual
        String name;
        String unit;
        double price;
        int qty;

        double subtotal() { return price * qty; }
    }

    private static final String[] UNIT_OPTIONS = {"Unidad", "Bandeja", "Bolsa"};

    private final LinearLayout root;
    private final ScrollView scroll;
    private final View editorCard;
    private final TextView totalView;
    private final TextView summaryView;
    private final TextView lineCountView;
    private final EditText nameEdit;
    private final EditText priceEdit;
    private final EditText qtyEdit;
    private final TextView unitBadge;
    private final TextView subtotalView;
    private final LinearLayout linesBox;
    private final TextView passBtn;
    private final TextView clearBtn;

    private final List<Line> lines = new ArrayList<>();
    private Product selectedProduct;
    private String currentUnit = "Unidad";
    private boolean syncingFields = false;

    public CalculatorScreen(MainActivity host) {
        this.host = host;
        this.c = host;
        root = Ui.column(c);
        root.setLayoutParams(Ui.lpMatch());
        root.setPadding(Ui.dp(c, 12), Ui.dp(c, 10), Ui.dp(c, 12), 0);

        // ---------- Encabezado ----------
        LinearLayout head = Ui.row(c);
        LinearLayout tcol = Ui.column(c);
        TextView title = Ui.text(c, "Calculadora", 24f, Ui.NEON);
        TextView sub = Ui.text(c, "Cuenta bandejas y bolsas por precio", 10.2f, Ui.NEON_DIM);
        tcol.addView(title);
        tcol.addView(Ui.space(c, 3));
        tcol.addView(sub);
        head.addView(tcol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        FrameLayout badge = new FrameLayout(c);
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setShape(GradientDrawable.OVAL);
        badgeBg.setColor(0xE60B5A3C);
        badgeBg.setStroke(Ui.dp(c, 1f), 0x66A8FF7A);
        badge.setBackground(badgeBg);
        badge.addView(new GlyphView(c, "calc", 26, Ui.NEON),
                new FrameLayout.LayoutParams(Ui.dp(c, 26), Ui.dp(c, 26), Gravity.CENTER));
        head.addView(badge, Ui.lp(Ui.dp(c, 48), Ui.dp(c, 48)));
        root.addView(head, Ui.lpMatchWrap());
        root.addView(Ui.space(c, 8));

        scroll = new ScrollView(c);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout content = Ui.column(c);
        content.setPadding(0, Ui.dp(c, 2), 0, Ui.dp(c, 22));
        scroll.addView(content, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // ---------- Total ----------
        GlassView totalCard = new GlassView(c);
        totalCard.setRadius(26);
        totalCard.setGlassColors(Ui.GLASS_DARK_TOP, Ui.GLASS_DARK_BOTTOM);
        totalCard.setInteractive(false);
        totalCard.setPadding(Ui.dp(c, 16), Ui.dp(c, 13), Ui.dp(c, 14), Ui.dp(c, 13));
        LinearLayout trow = Ui.row(c);
        LinearLayout tcol2 = Ui.column(c);
        TextView tLabel = Ui.text(c, "TOTAL DE LA CUENTA", 10f, Ui.NEON_DIM);
        tLabel.setLetterSpacing(0.1f);
        totalView = Ui.text(c, Ui.money(0), 30f, Ui.NEON);
        summaryView = Ui.text(c, "Sin productos todavía", 10.5f, Ui.NEON_DIM);
        summaryView.setSingleLine(true);
        summaryView.setEllipsize(TextUtils.TruncateAt.END);
        tcol2.addView(tLabel);
        tcol2.addView(Ui.space(c, 3));
        tcol2.addView(totalView);
        tcol2.addView(Ui.space(c, 3));
        tcol2.addView(summaryView);
        trow.addView(tcol2, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        totalCard.addView(trow, Ui.lpMatchWrap());
        content.addView(totalCard, Ui.lpMatchWrap());
        content.addView(Ui.space(c, 12));

        // ---------- Editor de línea ----------
        GlassView editor = new GlassView(c);
        editor.setRadius(26);
        editor.setGlassColors(0xF2F7FFF2, 0xE0D3F4DD);
        editor.setInteractive(false);
        editor.setPadding(Ui.dp(c, 14), Ui.dp(c, 13), Ui.dp(c, 14), Ui.dp(c, 14));
        editorCard = editor;
        LinearLayout ecol = Ui.column(c);
        ecol.addView(Ui.text(c, "Agregar a la cuenta", 15f, Ui.INK));
        ecol.addView(Ui.space(c, 4));
        TextView eHint = Ui.text(c, "Elige un producto del catálogo o escribe uno libre. Ajusta el precio y la cantidad de bandejas o bolsas.", 10.5f, Ui.INK_SOFT);
        eHint.setLineSpacing(0, 1.12f);
        ecol.addView(eHint, Ui.lpMatchWrap());
        ecol.addView(Ui.space(c, 10));

        ecol.addView(fieldLabel("Producto"));
        ecol.addView(Ui.space(c, 5));
        nameEdit = Ui.edit(c, "Producto o descripción", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        nameEdit.setFilters(new InputFilter[]{new InputFilter.LengthFilter(44)});
        nameEdit.setImeOptions(EditorInfo.IME_ACTION_NEXT);
        ecol.addView(nameEdit, Ui.lpMatchWrap());
        ecol.addView(Ui.space(c, 7));
        TextView pickBtn = Ui.lightButton(c, "Elegir del catálogo", v -> {
            host.vibrate(8);
            showProductPicker();
        });
        ecol.addView(pickBtn, Ui.lpMatchWrap());
        ecol.addView(Ui.space(c, 11));

        LinearLayout priceRow = Ui.row(c);
        LinearLayout priceCol = Ui.column(c);
        priceCol.addView(fieldLabel("Precio por unidad"));
        priceCol.addView(Ui.space(c, 5));
        priceEdit = Ui.edit(c, "0.00", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        priceEdit.setFilters(new InputFilter[]{new InputFilter.LengthFilter(9)});
        priceEdit.setImeOptions(EditorInfo.IME_ACTION_NEXT);
        priceEdit.setGravity(Gravity.CENTER);
        priceEdit.setSelectAllOnFocus(true);
        priceCol.addView(priceEdit, Ui.lpMatchWrap());
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        plp.setMargins(0, 0, Ui.dp(c, 8), 0);
        priceRow.addView(priceCol, plp);

        LinearLayout unitCol = Ui.column(c);
        unitCol.addView(fieldLabel("Unidad"));
        unitCol.addView(Ui.space(c, 5));
        unitBadge = Ui.textCenter(c, currentUnit, 12.5f, Ui.INK);
        unitBadge.setMinHeight(Ui.dp(c, 58));
        unitBadge.setMinWidth(Ui.dp(c, 104));
        unitBadge.setPadding(Ui.dp(c, 10), Ui.dp(c, 10), Ui.dp(c, 10), Ui.dp(c, 10));
        unitBadge.setGravity(Gravity.CENTER);
        unitBadge.setBackground(Ui.ripple(Ui.roundRect(0xE6FFFFFF, 18, 1.2f, 0xCCFFFFFF, c), 0x4406150F));
        unitBadge.setClickable(true);
        unitBadge.setFocusable(true);
        unitBadge.setContentDescription("Unidad. Toca para cambiar entre Unidad, Bandeja y Bolsa.");
        unitBadge.setOnClickListener(v -> {
            host.vibrate(8);
            int idx = -1;
            for (int i = 0; i < UNIT_OPTIONS.length; i++) {
                if (UNIT_OPTIONS[i].equalsIgnoreCase(currentUnit)) idx = i;
            }
            setUnit(UNIT_OPTIONS[(idx + 1) % UNIT_OPTIONS.length]);
        });
        unitCol.addView(unitBadge, Ui.lpWrap());
        priceRow.addView(unitCol);
        ecol.addView(priceRow, Ui.lpMatchWrap());
        ecol.addView(Ui.space(c, 11));

        ecol.addView(fieldLabel("Cantidad"));
        ecol.addView(Ui.space(c, 5));
        LinearLayout qtyRow = Ui.row(c);
        FrameLayout minusBtn = Ui.iconButton(c, "minus", 54, Ui.INK, 0xE6FFFFFF, v -> {
            host.vibrate(8);
            bumpQty(-1);
        });
        minusBtn.setContentDescription("Restar uno");
        qtyRow.addView(minusBtn);
        qtyEdit = Ui.edit(c, "1", InputType.TYPE_CLASS_NUMBER);
        qtyEdit.setFilters(new InputFilter[]{new InputFilter.LengthFilter(5)});
        qtyEdit.setImeOptions(EditorInfo.IME_ACTION_DONE);
        qtyEdit.setGravity(Gravity.CENTER);
        qtyEdit.setSelectAllOnFocus(true);
        qtyEdit.setText("1");
        LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        qlp.setMargins(Ui.dp(c, 8), 0, Ui.dp(c, 8), 0);
        qtyRow.addView(qtyEdit, qlp);
        FrameLayout plusBtn = Ui.iconButton(c, "plus", 54, Ui.NEON, 0xFF0B5A3C, v -> {
            host.vibrate(8);
            bumpQty(1);
        });
        plusBtn.setContentDescription("Sumar uno");
        qtyRow.addView(plusBtn);
        ecol.addView(qtyRow, Ui.lpMatchWrap());
        ecol.addView(Ui.space(c, 11));

        LinearLayout subRow = Ui.row(c);
        subRow.addView(Ui.text(c, "Subtotal", 12.5f, Ui.INK_SOFT),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        subtotalView = Ui.text(c, Ui.money(0), 18f, Ui.INK);
        subRow.addView(subtotalView);
        ecol.addView(subRow, Ui.lpMatchWrap());
        ecol.addView(Ui.space(c, 10));

        TextView addBtn = Ui.darkButton(c, "Agregar a la cuenta", v -> addLineFromEditor());
        ecol.addView(addBtn, Ui.lpMatchWrap());

        editor.addView(ecol, Ui.lpMatchWrap());
        content.addView(editor, Ui.lpMatchWrap());
        content.addView(Ui.space(c, 14));

        // ---------- Cuenta ----------
        LinearLayout listHead = Ui.row(c);
        listHead.setPadding(Ui.dp(c, 4), Ui.dp(c, 2), Ui.dp(c, 4), Ui.dp(c, 7));
        TextView listTitle = Ui.text(c, "CUENTA", 11.5f, Ui.NEON);
        listTitle.setLetterSpacing(0.12f);
        listHead.addView(listTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        lineCountView = Ui.textCenter(c, "0", 11f, Ui.INK);
        lineCountView.setPadding(Ui.dp(c, 11), Ui.dp(c, 5), Ui.dp(c, 11), Ui.dp(c, 5));
        lineCountView.setBackground(Ui.pill(0xCCFFFFFF, 1, 0x88FFFFFF, c));
        listHead.addView(lineCountView);
        content.addView(listHead, Ui.lpMatchWrap());

        linesBox = Ui.column(c);
        content.addView(linesBox, Ui.lpMatchWrap());

        LinearLayout actions = Ui.row(c);
        clearBtn = Ui.lightButton(c, "Limpiar", v -> confirmClear());
        actions.addView(clearBtn);
        actions.addView(Ui.space(c, 8));
        passBtn = Ui.darkButton(c, "Pasar al pedido", v -> passToOrder());
        actions.addView(passBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams alp = Ui.lpMatchWrap();
        alp.setMargins(0, Ui.dp(c, 12), 0, 0);
        content.addView(actions, alp);
        TextView note = Ui.textCenter(c, "La cuenta se suma al pedido actual cuando tocas «Pasar al pedido».", 10f, Ui.NEON_DIM);
        note.setLineSpacing(0, 1.12f);
        LinearLayout.LayoutParams nlp = Ui.lpMatchWrap();
        nlp.setMargins(Ui.dp(c, 6), Ui.dp(c, 9), Ui.dp(c, 6), 0);
        content.addView(note, nlp);

        bindLive();
        qtyEdit.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE || actionId == EditorInfo.IME_ACTION_GO) {
                addLineFromEditor();
                return true;
            }
            return false;
        });

        render();
    }

    public View view() { return root; }

    /** Se llama cuando cambian los datos (catálogo, pedidos) sin perder la cuenta en curso. */
    public void refresh() {
        render();
    }

    private TextView fieldLabel(String text) {
        TextView tv = Ui.text(c, text, 10.5f, Ui.INK_MUTE);
        tv.setLetterSpacing(0.05f);
        return tv;
    }

    private void setUnit(String unit) {
        String u = unit == null ? "" : unit.trim();
        currentUnit = u.isEmpty() ? "Unidad" : u;
        if (unitBadge != null) unitBadge.setText(currentUnit);
    }

    private void bindLive() {
        TextWatcher w = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                if (!syncingFields) updateEditorSubtotal();
            }
        };
        nameEdit.addTextChangedListener(w);
        priceEdit.addTextChangedListener(w);
        qtyEdit.addTextChangedListener(w);
    }

    private void updateEditorSubtotal() {
        if (subtotalView == null) return;
        double p = parsePriceLoose(Ui.str(priceEdit));
        int q = parseQty();
        subtotalView.setText(Ui.money(p * Math.max(0, q)));
    }

    private int parseQty() {
        String t = Ui.str(qtyEdit);
        if (t.isEmpty()) return 1;
        try {
            return Math.max(0, Math.min(99999, Integer.parseInt(t)));
        } catch (Exception e) {
            return 0;
        }
    }

    private double parsePriceLoose(String s) {
        if (s == null) return 0;
        String t = s.trim().replace(',', '.').replace("$", "");
        if (t.isEmpty()) return 0;
        try {
            double d = Double.parseDouble(t);
            if (Double.isNaN(d) || Double.isInfinite(d) || d < 0) return 0;
            return d;
        } catch (Exception e) {
            return 0;
        }
    }

    private double parsePriceStrict(String s) {
        double d = parsePriceLoose(s);
        if (d <= 0 || d > 1000000) return -1;
        return Math.round(d * 100.0) / 100.0;
    }

    private void bumpQty(int delta) {
        int q = parseQty();
        if (q <= 0) q = 1;
        q = Math.max(1, Math.min(99999, q + delta));
        qtyEdit.setText(String.valueOf(q));
        try { qtyEdit.setSelection(qtyEdit.getText().length()); } catch (Exception ignored) {}
        updateEditorSubtotal();
    }

    private void addLineFromEditor() {
        String name = Ui.str(nameEdit);
        double price = parsePriceStrict(Ui.str(priceEdit));
        int qty = parseQty();
        if (name.isEmpty() && selectedProduct != null) name = selectedProduct.name;
        if (name.isEmpty()) {
            host.toast("Escribe el producto o elige uno del catálogo");
            nameEdit.requestFocus();
            return;
        }
        if (price <= 0) {
            host.toast("Escribe un precio mayor que 0");
            priceEdit.requestFocus();
            return;
        }
        if (qty <= 0) {
            host.toast("La cantidad debe ser 1 o más");
            qtyEdit.requestFocus();
            return;
        }
        Line l = new Line();
        boolean catalogPrice = selectedProduct != null && name.equalsIgnoreCase(selectedProduct.name)
                && Math.abs(price - selectedProduct.price) < 0.005;
        if (catalogPrice) {
            l.productId = selectedProduct.id;
            l.name = selectedProduct.name;
            l.unit = selectedProduct.unit == null ? "" : selectedProduct.unit;
            l.price = selectedProduct.price;
        } else {
            l.productId = 0;
            l.name = name;
            l.unit = currentUnit;
            l.price = price;
        }
        l.qty = qty;

        // Si ya existe una línea igual, solo suma la cantidad.
        boolean merged = false;
        for (Line ex : lines) {
            boolean same = ex.productId > 0 && l.productId > 0
                    ? ex.productId == l.productId
                    : ex.productId == 0 && l.productId == 0 && ex.name.equalsIgnoreCase(l.name)
                    && ex.unit.equalsIgnoreCase(l.unit) && Math.abs(ex.price - l.price) < 0.005;
            if (same) {
                ex.qty = Math.min(99999, ex.qty + l.qty);
                merged = true;
                break;
            }
        }
        if (!merged) lines.add(l);

        host.vibrate(12);
        hideKeyboard();
        syncingFields = true;
        selectedProduct = null;
        nameEdit.setText("");
        priceEdit.setText("");
        qtyEdit.setText("1");
        setUnit("Unidad");
        syncingFields = false;
        updateEditorSubtotal();
        render();
        host.toast("Agregado: " + l.name + " · " + Ui.money(l.price * l.qty));
    }

    private void render() {
        double total = 0;
        int units = 0;
        for (Line l : lines) {
            total += l.subtotal();
            units += l.qty;
        }
        totalView.setText(Ui.money(total));
        summaryView.setText(lines.isEmpty() ? "Sin productos todavía"
                : lines.size() + (lines.size() == 1 ? " línea" : " líneas") + " · "
                + units + (units == 1 ? " unidad" : " unidades"));
        lineCountView.setText(String.valueOf(lines.size()));
        passBtn.setText(lines.isEmpty() ? "Pasar al pedido" : "Pasar al pedido · " + Ui.money(total));
        clearBtn.setAlpha(lines.isEmpty() ? 0.5f : 1f);
        passBtn.setAlpha(lines.isEmpty() ? 0.5f : 1f);

        linesBox.removeAllViews();
        if (lines.isEmpty()) {
            GlassView empty = new GlassView(c);
            empty.setRadius(24);
            empty.setGlassColors(0xCCF7FFF2, 0x99D3F4DD);
            empty.setInteractive(false);
            empty.setPadding(Ui.dp(c, 16), Ui.dp(c, 20), Ui.dp(c, 16), Ui.dp(c, 20));
            TextView tv = Ui.textCenter(c,
                    "Todavía no hay nada en la cuenta.\nElige un producto, pon la cantidad y toca «Agregar a la cuenta».",
                    11.5f, Ui.INK_SOFT);
            tv.setLineSpacing(0, 1.15f);
            empty.addView(tv, Ui.lpMatchWrap());
            linesBox.addView(empty, Ui.lpMatchWrap());
        } else {
            for (int i = 0; i < lines.size(); i++) {
                final int idx = i;
                linesBox.addView(lineCard(idx), Ui.lpMatchWrap());
                linesBox.addView(Ui.space(c, 7));
            }
        }
    }

    private View lineCard(final int index) {
        final Line l = lines.get(index);
        GlassView card = new GlassView(c);
        card.setRadius(22);
        card.setGlassColors(0xF2F7FFF2, 0xE0D3F4DD);
        card.setInteractive(false);
        card.setPadding(Ui.dp(c, 12), Ui.dp(c, 10), Ui.dp(c, 8), Ui.dp(c, 10));

        LinearLayout row = Ui.row(c);
        LinearLayout col = Ui.column(c);
        TextView name = Ui.text(c, l.name, 13.5f, Ui.INK);
        name.setMaxLines(2);
        name.setEllipsize(TextUtils.TruncateAt.END);
        String detail = l.qty + " × " + Ui.money(l.price) + (l.unit == null || l.unit.isEmpty() ? "" : " · " + l.unit);
        TextView meta = Ui.text(c, detail, 11f, Ui.INK_SOFT);
        meta.setSingleLine(true);
        meta.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(name, Ui.lpMatchWrap());
        col.addView(Ui.space(c, 3));
        col.addView(meta, Ui.lpMatchWrap());
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(Ui.space(c, 6));
        TextView sub = Ui.text(c, Ui.money(l.subtotal()), 16f, Ui.INK);
        sub.setSingleLine(true);
        row.addView(sub);
        row.addView(Ui.space(c, 4));
        FrameLayout del = Ui.iconButton(c, "trash", 44, Ui.DANGER, 0xE6FFFFFF, v -> {
            host.vibrate(12);
            if (index >= 0 && index < lines.size()) {
                lines.remove(index);
                render();
            }
        });
        del.setContentDescription("Quitar " + l.name);
        row.addView(del);

        card.addView(row, Ui.lpMatchWrap());
        return card;
    }

    private void confirmClear() {
        if (lines.isEmpty()) {
            host.toast("La cuenta ya está vacía");
            return;
        }
        GlassView card = Ui.sheetCard(c);
        card.setRadius(28);
        LinearLayout col = Ui.column(c);
        col.addView(Ui.text(c, "¿Limpiar la cuenta?", 18f, Ui.INK));
        col.addView(Ui.space(c, 8));
        TextView msg = Ui.text(c, "Se borrarán las " + lines.size() + " líneas de la calculadora. El pedido actual no se toca.",
                11f, Ui.INK_SOFT);
        msg.setLineSpacing(0, 1.12f);
        col.addView(msg);
        col.addView(Ui.space(c, 16));
        LinearLayout btns = Ui.row(c);
        TextView cancel = Ui.lightButton(c, "Cancelar", v -> {});
        btns.addView(cancel);
        btns.addView(new android.widget.Space(c), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView ok = Ui.darkButton(c, "Limpiar", v -> {});
        btns.addView(ok);
        col.addView(btns, Ui.lpMatchWrap());
        card.addView(col, Ui.lpMatchWrap());
        final Dialog dlg = Ui.sheet(host, card, true);
        cancel.setOnClickListener(v -> dlg.dismiss());
        ok.setOnClickListener(v -> {
            dlg.dismiss();
            lines.clear();
            host.vibrate(12);
            render();
        });
        dlg.show();
    }

    private void passToOrder() {
        if (lines.isEmpty()) {
            host.toast("La cuenta está vacía: agrega productos primero");
            return;
        }
        Order draft = store.getOrCreateDraft();
        int units = 0;
        double total = 0;
        for (Line l : lines) {
            Product p = l.productId > 0 ? store.product(l.productId) : null;
            if (p != null && p.active && Math.abs(p.price - l.price) < 0.005) {
                store.addItem(draft.id, p.id, l.qty);
            } else {
                store.addCustomItem(draft.id, l.name, l.unit, l.price, l.qty);
            }
            units += l.qty;
            total += l.subtotal();
        }
        lines.clear();
        render();
        host.vibrate(18);
        host.onBrainDataChanged();
        host.navigate("home");
        host.toast("Pasado al pedido: " + units + (units == 1 ? " artículo" : " artículos") + " · " + Ui.money(total));
    }

    // ------------------------------------------------------------------
    // Selector de producto del catálogo
    // ------------------------------------------------------------------

    private static String normText(String s) {
        if (s == null) return "";
        String n = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return n.toLowerCase(Locale.ROOT);
    }

    private void showProductPicker() {
        hideKeyboard();
        GlassView card = Ui.sheetCard(c);
        card.setRadius(28);
        card.setPadding(Ui.dp(c, 14), Ui.dp(c, 14), Ui.dp(c, 14), Ui.dp(c, 12));
        LinearLayout col = Ui.column(c);

        LinearLayout head = Ui.row(c);
        head.addView(Ui.text(c, "Elegir producto", 18f, Ui.INK),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final Dialog[] dlgRef = new Dialog[1];
        FrameLayout close = Ui.iconButton(c, "close", 44, Ui.INK, 0xE6FFFFFF, v -> {
            if (dlgRef[0] != null) dlgRef[0].dismiss();
        });
        close.setContentDescription("Cerrar");
        head.addView(close);
        col.addView(head, Ui.lpMatchWrap());
        col.addView(Ui.space(c, 8));

        final EditText search = Ui.edit(c, "Buscar producto…", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        col.addView(search, Ui.lpMatchWrap());
        col.addView(Ui.space(c, 8));

        final MaxScrollView listScroll = new MaxScrollView(c);
        listScroll.setVerticalScrollBarEnabled(false);
        listScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        final int maxNormal = (int) (c.getResources().getDisplayMetrics().heightPixels * 0.42f);
        final int maxTyping = (int) (c.getResources().getDisplayMetrics().heightPixels * 0.20f);
        listScroll.setMaxHeight(maxNormal);
        final LinearLayout listBox = Ui.column(c);
        listBox.setPadding(0, 0, 0, Ui.dp(c, 4));
        listScroll.addView(listBox, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        col.addView(listScroll, Ui.lpMatchWrap());

        card.addView(col, Ui.lpMatchWrap());
        final Dialog dlg = Ui.sheet(host, card, true);
        dlgRef[0] = dlg;

        fillPickerList(listBox, "", dlg);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                fillPickerList(listBox, Ui.str(search), dlg);
                listScroll.scrollTo(0, 0);
            }
        });
        search.setOnFocusChangeListener((v, hasFocus) -> listScroll.setMaxHeight(hasFocus ? maxTyping : maxNormal));
        dlg.show();
    }

    private void fillPickerList(LinearLayout listBox, String query, final Dialog dlg) {
        listBox.removeAllViews();
        List<Product> products = store.allActiveProducts();
        String q = normText(query);
        int shown = 0;
        for (final Product p : products) {
            if (!q.isEmpty() && !normText(p.name).contains(q)) continue;
            shown++;
            LinearLayout row = Ui.row(c);
            row.setPadding(Ui.dp(c, 12), Ui.dp(c, 10), Ui.dp(c, 10), Ui.dp(c, 10));
            row.setBackground(Ui.ripple(Ui.roundRect(0x99FFFFFF, 18, 1f, 0x66FFFFFF, c), 0x4406150F));
            row.setClickable(true);
            row.setFocusable(true);
            LinearLayout texts = Ui.column(c);
            TextView name = Ui.text(c, p.name, 13f, Ui.INK);
            name.setMaxLines(2);
            name.setEllipsize(TextUtils.TruncateAt.END);
            String unit = p.unit == null || p.unit.trim().isEmpty() ? "" : " · " + p.unit;
            TextView meta = Ui.text(c, Ui.money(p.price) + unit, 11f, Ui.INK_SOFT);
            meta.setSingleLine(true);
            texts.addView(name, Ui.lpMatchWrap());
            texts.addView(Ui.space(c, 3));
            texts.addView(meta, Ui.lpMatchWrap());
            row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(new GlyphView(c, "chevron_right", 18, Ui.INK_SOFT), Ui.lp(Ui.dp(c, 18), Ui.dp(c, 18)));
            row.setOnClickListener(v -> {
                host.vibrate(10);
                dlg.dismiss();
                selectProduct(p);
            });
            LinearLayout.LayoutParams rlp = Ui.lpMatchWrap();
            rlp.setMargins(0, 0, 0, Ui.dp(c, 6));
            listBox.addView(row, rlp);
        }
        if (shown == 0) {
            TextView empty = Ui.textCenter(c,
                    "No encontré ese producto en el catálogo.\nPuedes escribirlo manualmente en el campo Producto.",
                    11.5f, Ui.INK_SOFT);
            empty.setPadding(Ui.dp(c, 10), Ui.dp(c, 22), Ui.dp(c, 10), Ui.dp(c, 22));
            listBox.addView(empty, Ui.lpMatchWrap());
        }
    }

    private void selectProduct(Product p) {
        selectedProduct = p;
        syncingFields = true;
        nameEdit.setText(p.name);
        priceEdit.setText(String.format(Locale.US, "%.2f", p.price));
        qtyEdit.setText("1");
        setUnit(p.unit);
        syncingFields = false;
        updateEditorSubtotal();
        hideKeyboard();
        scroll.post(() -> scroll.smoothScrollTo(0, Math.max(0, editorCard.getTop() - Ui.dp(c, 6))));
    }

    private void hideKeyboard() {
        try {
            InputMethodManager imm = (InputMethodManager) c.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null && c instanceof Activity) {
                View f = ((Activity) c).getCurrentFocus();
                if (f != null) imm.hideSoftInputFromWindow(f.getWindowToken(), 0);
            }
            nameEdit.clearFocus();
            priceEdit.clearFocus();
            qtyEdit.clearFocus();
        } catch (Exception ignored) {}
    }
}
