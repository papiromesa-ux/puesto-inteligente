package com.puestointeligente.app;

import android.app.Dialog;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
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

/** Administración del catálogo: productos, precios, iconos, orden y categorías. */
public class CatalogScreen {
    private final MainActivity host;
    private final Context c;
    private final Store store = Store.get();

    private final LinearLayout root;
    private final TextView subtitle;
    private final LinearLayout chipsBox;
    private final LinearLayout listBox;

    private long selectedCategory = 0;

    public CatalogScreen(MainActivity host) {
        this.host = host;
        this.c = host;
        root = Ui.column(c);
        root.setLayoutParams(Ui.lpMatch());
        root.setPadding(Ui.dp(c, 12), Ui.dp(c, 10), Ui.dp(c, 12), 0);

        // Barra superior
        LinearLayout top = Ui.row(c);
        FrameLayout back = Ui.iconButton(c, "chevron_left", 40, Ui.INK, 0xE6FFFFFF, v -> host.navigate("settings"));
        top.addView(back);
        LinearLayout titleCol = Ui.column(c);
        TextView title = Ui.text(c, "Catálogo", 21f, Ui.NEON);
        subtitle = Ui.text(c, "", 10.2f, Ui.NEON_DIM);
        titleCol.addView(title);
        titleCol.addView(Ui.space(c, 2));
        titleCol.addView(subtitle);
        LinearLayout.LayoutParams tclp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tclp.setMargins(Ui.dp(c, 10), 0, Ui.dp(c, 8), 0);
        top.addView(titleCol, tclp);
        TextView addBtn = Ui.darkButton(c, "+ Producto", v -> {
            if (store.categories().isEmpty()) {
                host.toast("Primero crea una categoría");
                showCategoriesDialog();
            } else {
                openProductEditor(null);
            }
        });
        top.addView(addBtn);
        root.addView(top, Ui.lpMatchWrap());
        root.addView(Ui.space(c, 8));

        // Chips + botón categorías
        LinearLayout filterRow = Ui.row(c);
        HorizontalScrollView hs = new HorizontalScrollView(c);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setOverScrollMode(View.OVER_SCROLL_NEVER);
        chipsBox = Ui.row(c);
        chipsBox.setPadding(Ui.dp(c, 1), Ui.dp(c, 2), Ui.dp(c, 1), Ui.dp(c, 4));
        hs.addView(chipsBox);
        filterRow.addView(hs, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView catsBtn = Ui.lightButton(c, "Categorías", v -> showCategoriesDialog());
        LinearLayout.LayoutParams cblp = Ui.lpWrap();
        cblp.setMargins(Ui.dp(c, 8), 0, 0, 0);
        filterRow.addView(catsBtn, cblp);
        root.addView(filterRow, Ui.lpMatchWrap());

        // Lista
        ScrollView sv = new ScrollView(c);
        sv.setFillViewport(true);
        sv.setClipToPadding(false);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.setVerticalScrollBarEnabled(false);
        listBox = Ui.column(c);
        listBox.setPadding(0, Ui.dp(c, 4), 0, Ui.dp(c, 20));
        sv.addView(listBox, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        refresh();
    }

    public View view() { return root; }

    public void refresh() {
        List<Category> cats = store.categories();
        boolean found = selectedCategory == 0;
        for (Category cat : cats) if (cat.id == selectedCategory) found = true;
        if (!found) selectedCategory = 0;

        List<Product> all = store.allActiveProducts();
        subtitle.setText(all.size() + " productos activos · " + cats.size() + " categorías");

        chipsBox.removeAllViews();
        chipsBox.addView(Ui.chip(c, "Todas", selectedCategory == 0, v -> {
            selectedCategory = 0;
            host.vibrate(8);
            refresh();
        }));
        for (Category cat : cats) {
            TextView chip = Ui.chip(c, cat.name, selectedCategory == cat.id, v -> {
                selectedCategory = cat.id;
                host.vibrate(8);
                refresh();
            });
            LinearLayout.LayoutParams lp = Ui.lpWrap();
            lp.setMargins(Ui.dp(c, 6), 0, 0, 0);
            chipsBox.addView(chip, lp);
        }

        listBox.removeAllViews();
        if (cats.isEmpty()) {
            GlassView empty = Ui.sheetCard(c);
            empty.setRadius(24);
            LinearLayout col = Ui.column(c);
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            col.addView(Ui.textCenter(c, "No hay categorías", 14f, Ui.INK));
            col.addView(Ui.space(c, 6));
            col.addView(Ui.textCenter(c, "Crea una categoría para poder agregar productos.", 10f, Ui.INK_SOFT));
            col.addView(Ui.space(c, 12));
            col.addView(Ui.darkButton(c, "+ Nueva categoría", v -> showCategoriesDialog()));
            empty.addView(col, Ui.lpMatchWrap());
            listBox.addView(empty, Ui.lpMatchWrap());
            return;
        }

        boolean anyShown = false;
        for (int ci = 0; ci < cats.size(); ci++) {
            Category cat = cats.get(ci);
            if (selectedCategory != 0 && cat.id != selectedCategory) continue;
            anyShown = true;
            List<Product> prods = store.productsByCategory(cat.id);
            listBox.addView(categoryHeader(cat, ci, cats.size(), prods.size()), Ui.lpMatchWrap());
            if (prods.isEmpty()) {
                TextView empty = Ui.text(c, "Sin productos en esta categoría. Toca «+ Producto» para agregar el primero.", 10.5f, Ui.NEON_DIM);
                empty.setPadding(Ui.dp(c, 8), Ui.dp(c, 2), Ui.dp(c, 8), Ui.dp(c, 8));
                listBox.addView(empty, Ui.lpMatchWrap());
            } else {
                for (int pi = 0; pi < prods.size(); pi++) {
                    View card = productRow(prods.get(pi), pi, prods.size());
                    LinearLayout.LayoutParams lp = Ui.lpMatchWrap();
                    lp.setMargins(0, Ui.dp(c, 4), 0, Ui.dp(c, 4));
                    listBox.addView(card, lp);
                }
            }
            listBox.addView(Ui.space(c, 8));
        }
        if (!anyShown) {
            GlassView empty = Ui.sheetCard(c);
            empty.addView(Ui.textCenter(c, "No hay productos en esta categoría.", 11f, Ui.INK_SOFT));
            listBox.addView(empty, Ui.lpMatchWrap());
        }
    }

    // ------------------------------------------------------------------
    // Filas del catálogo
    // ------------------------------------------------------------------

    private View categoryHeader(Category cat, int index, int total, int productCount) {
        LinearLayout box = Ui.column(c);
        box.setPadding(Ui.dp(c, 6), Ui.dp(c, 8), Ui.dp(c, 2), Ui.dp(c, 4));
        LinearLayout top = Ui.row(c);
        TextView name = Ui.text(c, cat.name, 15.5f, Ui.NEON);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        top.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView count = Ui.text(c, String.valueOf(productCount), 10.2f, Ui.INK);
        count.setPadding(Ui.dp(c, 9), Ui.dp(c, 4), Ui.dp(c, 9), Ui.dp(c, 4));
        count.setBackground(Ui.pill(0xCCFFFFFF, 1, 0x88FFFFFF, c));
        top.addView(count);
        box.addView(top, Ui.lpMatchWrap());
        box.addView(Ui.space(c, 6));
        LinearLayout row = Ui.row(c);
        row.setGravity(Gravity.END);
        FrameLayout up = Ui.iconButton(c, "arrow_up", 44, Ui.NEON, 0x33FFFFFF, v -> {
            if (index > 0) {
                store.moveCategory(cat.id, -1);
                host.vibrate(10);
                refresh();
            }
        });
        if (index == 0) up.setAlpha(0.35f);
        row.addView(up);
        row.addView(Ui.space(c, 6));
        FrameLayout down = Ui.iconButton(c, "arrow_down", 44, Ui.NEON, 0x33FFFFFF, v -> {
            if (index < total - 1) {
                store.moveCategory(cat.id, 1);
                host.vibrate(10);
                refresh();
            }
        });
        if (index >= total - 1) down.setAlpha(0.35f);
        row.addView(down);
        row.addView(Ui.space(c, 6));
        row.addView(Ui.iconButton(c, "edit", 44, Ui.NEON, 0x33FFFFFF, v -> showCategoryNameDialog(cat)));
        row.addView(Ui.space(c, 6));
        row.addView(Ui.iconButton(c, "trash", 44, Ui.NEON, 0x33FFFFFF, v -> {
            if (store.categoryProductCount(cat.id) > 0) {
                host.toast("Solo se pueden borrar categorías vacías. Mueve o borra sus productos primero.");
            } else {
                store.deleteCategory(cat.id);
                host.vibrate(14);
                host.toast("Categoría eliminada");
                refresh();
            }
        }));
        box.addView(row, Ui.lpMatchWrap());
        return box;
    }

    private View productRow(Product p, int index, int count) {
        GlassView card = new GlassView(c);
        card.setRadius(19);
        card.setGlassColors(0xF2F7FFF2, 0xE0D3F4DD);
        card.setPadding(Ui.dp(c, 11), Ui.dp(c, 10), Ui.dp(c, 11), Ui.dp(c, 10));
        LinearLayout box = Ui.column(c);
        LinearLayout row = Ui.row(c);

        FrameLayout iconWrap = new FrameLayout(c);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(Ui.dp(c, 14));
        bg.setColor(0x99FFFFFF);
        bg.setStroke(Ui.dp(c, 0.8f), 0x55FFFFFF);
        iconWrap.setBackground(bg);
        String icon = p.icon == null || p.icon.isEmpty() ? "apple" : p.icon;
        iconWrap.addView(new GlyphView(c, icon, 26, Ui.INK),
                new FrameLayout.LayoutParams(Ui.dp(c, 26), Ui.dp(c, 26), Gravity.CENTER));
        row.addView(iconWrap, Ui.lp(Ui.dp(c, 44), Ui.dp(c, 44)));
        row.addView(Ui.space(c, 9));

        LinearLayout col = Ui.column(c);
        TextView name = Ui.text(c, p.name, 12.5f, Ui.INK);
        name.setMaxLines(2);
        name.setEllipsize(TextUtils.TruncateAt.END);
        name.setLineSpacing(0, 1.04f);
        TextView meta = Ui.text(c, Ui.money(p.price) + " · " + p.unit, 10.4f, Ui.INK_SOFT);
        meta.setSingleLine(true);
        meta.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(name, Ui.lpMatchWrap());
        col.addView(Ui.space(c, 3));
        col.addView(meta, Ui.lpMatchWrap());
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        box.addView(row, Ui.lpMatchWrap());
        box.addView(Ui.space(c, 8));

        LinearLayout controls = Ui.row(c);
        controls.setGravity(Gravity.END);
        FrameLayout up = Ui.iconButton(c, "arrow_up", 44, Ui.INK, 0xCCFFFFFF, v -> {
            if (index > 0) {
                store.moveProduct(p.id, -1);
                host.vibrate(10);
                refresh();
            }
        });
        if (index == 0) up.setAlpha(0.3f);
        controls.addView(up);
        controls.addView(Ui.space(c, 5));
        FrameLayout down = Ui.iconButton(c, "arrow_down", 44, Ui.INK, 0xCCFFFFFF, v -> {
            if (index < count - 1) {
                store.moveProduct(p.id, 1);
                host.vibrate(10);
                refresh();
            }
        });
        if (index >= count - 1) down.setAlpha(0.3f);
        controls.addView(down);
        controls.addView(Ui.space(c, 5));
        controls.addView(Ui.iconButton(c, "edit", 44, Ui.NEON, 0xFF0B5A3C, v -> openProductEditor(p)));
        controls.addView(Ui.space(c, 5));
        controls.addView(Ui.iconButton(c, "trash", 44, 0xFFB3261E, 0x33B3261E, v -> confirmDeleteProduct(p)));
        box.addView(controls, Ui.lpMatchWrap());

        card.addView(box, Ui.lpMatchWrap());
        return card;
    }

    private void confirmDeleteProduct(Product p) {
        GlassView card = Ui.sheetCard(c);
        card.setRadius(28);
        LinearLayout col = Ui.column(c);
        col.addView(Ui.text(c, "¿Borrar producto?", 18f, Ui.INK));
        col.addView(Ui.space(c, 8));
        TextView msg = Ui.text(c, "«" + p.name + "» dejará de aparecer en el catálogo. Los pedidos ya guardados conservan su detalle y precio.", 11f, Ui.INK_SOFT);
        msg.setLineSpacing(0, 1.12f);
        col.addView(msg);
        col.addView(Ui.space(c, 16));
        LinearLayout btns = Ui.row(c);
        TextView cancel = Ui.lightButton(c, "Cancelar", v -> {});
        btns.addView(cancel);
        btns.addView(new Space(c), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView del = Ui.darkButton(c, "Borrar", v -> {});
        btns.addView(del);
        col.addView(btns, Ui.lpMatchWrap());
        card.addView(col, Ui.lpMatchWrap());
        final Dialog dlg = Ui.sheet(host, card, true);
        cancel.setOnClickListener(v -> dlg.dismiss());
        del.setOnClickListener(v -> {
            dlg.dismiss();
            store.deleteProduct(p.id);
            host.vibrate(16);
            host.toast("Producto borrado del catálogo");
            refresh();
        });
        dlg.show();
    }

    // ------------------------------------------------------------------
    // Editor de producto
    // ------------------------------------------------------------------

    private void openProductEditor(Product existing) {
        final List<Category> cats = store.categories();
        if (cats.isEmpty()) {
            host.toast("Primero crea una categoría");
            return;
        }
        final boolean isNew = existing == null;
        long defaultCat = existing != null ? existing.categoryId : (selectedCategory != 0 ? selectedCategory : cats.get(0).id);
        boolean catFound = false;
        for (Category cat : cats) if (cat.id == defaultCat) catFound = true;
        if (!catFound) defaultCat = cats.get(0).id;

        final long[] catSel = {defaultCat};
        final String[] iconSel = {existing != null && existing.icon != null ? existing.icon : "apple"};

        GlassView card = Ui.sheetCard(c);
        card.setRadius(28);
        ScrollView sv = new ScrollView(c);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        int maxH = (int) (c.getResources().getDisplayMetrics().heightPixels * 0.70f);
        card.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, maxH));

        LinearLayout col = Ui.column(c);
        col.setPadding(Ui.dp(c, 2), Ui.dp(c, 2), Ui.dp(c, 2), Ui.dp(c, 4));
        sv.addView(col, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout titleRow = Ui.row(c);
        titleRow.addView(Ui.text(c, isNew ? "Nuevo producto" : "Editar producto", 18f, Ui.INK),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        FrameLayout close = Ui.iconButton(c, "close", 32, Ui.INK, 0xFFE8F7E4, v -> {});
        titleRow.addView(close);
        col.addView(titleRow, Ui.lpMatchWrap());
        col.addView(Ui.space(c, 12));

        col.addView(fieldLabel("Nombre del producto"));
        col.addView(Ui.space(c, 5));
        EditText nameEdit = Ui.edit(c, "Ej. Bandeja de fresa grande", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        nameEdit.setFilters(new InputFilter[]{new InputFilter.LengthFilter(70)});
        if (existing != null) nameEdit.setText(existing.name);
        col.addView(nameEdit, Ui.lpMatchWrap());
        col.addView(Ui.space(c, 10));

        LinearLayout priceUnitRow = Ui.row(c);
        priceUnitRow.setGravity(Gravity.TOP);
        LinearLayout priceCol = Ui.column(c);
        priceCol.addView(fieldLabel("Precio (" + Prefs.get().currency() + ")"));
        priceCol.addView(Ui.space(c, 5));
        EditText priceEdit = Ui.edit(c, "1.00", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        priceEdit.setFilters(new InputFilter[]{new InputFilter.LengthFilter(9)});
        priceEdit.setText(Ui.moneyPlain(existing != null ? existing.price : 1.00));
        priceCol.addView(priceEdit, Ui.lpMatchWrap());
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        plp.setMargins(0, 0, Ui.dp(c, 8), 0);
        priceUnitRow.addView(priceCol, plp);
        LinearLayout unitCol = Ui.column(c);
        unitCol.addView(fieldLabel("Unidad"));
        unitCol.addView(Ui.space(c, 5));
        EditText unitEdit = Ui.edit(c, "Bandeja", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        unitEdit.setFilters(new InputFilter[]{new InputFilter.LengthFilter(18)});
        unitEdit.setText(existing != null && existing.unit != null ? existing.unit : "Bandeja");
        unitCol.addView(unitEdit, Ui.lpMatchWrap());
        priceUnitRow.addView(unitCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        col.addView(priceUnitRow, Ui.lpMatchWrap());
        col.addView(Ui.space(c, 6));

        LinearLayout unitPresets = Ui.row(c);
        String[] units = {"Bandeja", "Bolsa", "Caja", "Unidad"};
        for (int i = 0; i < units.length; i++) {
            final String u = units[i];
            TextView ub = Ui.chip(c, u, false, v -> unitEdit.setText(u));
            if (i > 0) {
                LinearLayout.LayoutParams ulp = Ui.lpWrap();
                ulp.setMargins(Ui.dp(c, 5), 0, 0, 0);
                unitPresets.addView(ub, ulp);
            } else unitPresets.addView(ub);
        }
        col.addView(unitPresets, Ui.lpMatchWrap());
        col.addView(Ui.space(c, 11));

        col.addView(fieldLabel("Categoría"));
        col.addView(Ui.space(c, 6));
        HorizontalScrollView catScroll = new HorizontalScrollView(c);
        catScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout catChips = Ui.row(c);
        final List<TextView> catChipViews = new ArrayList<>();
        for (int i = 0; i < cats.size(); i++) {
            final Category cat = cats.get(i);
            TextView chip = Ui.chip(c, cat.name, cat.id == catSel[0], v -> {
                catSel[0] = cat.id;
                for (int k = 0; k < cats.size(); k++) {
                    styleSelectChip(catChipViews.get(k), cats.get(k).id == catSel[0]);
                }
            });
            catChipViews.add(chip);
            LinearLayout.LayoutParams lp = Ui.lpWrap();
            if (i > 0) lp.setMargins(Ui.dp(c, 6), 0, 0, 0);
            catChips.addView(chip, lp);
        }
        catScroll.addView(catChips);
        col.addView(catScroll, Ui.lpMatchWrap());
        col.addView(Ui.space(c, 11));

        col.addView(fieldLabel("Icono"));
        col.addView(Ui.space(c, 6));
        final List<FrameLayout> iconWraps = new ArrayList<>();
        for (int start = 0; start < GlyphView.PRODUCT_ICONS.length; start += 4) {
            LinearLayout iconRow = Ui.row(c);
            iconRow.setGravity(Gravity.TOP);
            for (int k = 0; k < 4; k++) {
                int idx = start + k;
                LinearLayout.LayoutParams cellLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                cellLp.setMargins(Ui.dp(c, 2), Ui.dp(c, 2), Ui.dp(c, 2), Ui.dp(c, 5));
                if (idx >= GlyphView.PRODUCT_ICONS.length) {
                    iconRow.addView(new Space(c), cellLp);
                    continue;
                }
                final String ic = GlyphView.PRODUCT_ICONS[idx];
                LinearLayout cell = Ui.column(c);
                cell.setGravity(Gravity.CENTER_HORIZONTAL);
                FrameLayout iw = new FrameLayout(c);
                iw.addView(new GlyphView(c, ic, 27, Ui.INK),
                        new FrameLayout.LayoutParams(Ui.dp(c, 27), Ui.dp(c, 27), Gravity.CENTER));
                iconWraps.add(iw);
                cell.addView(iw, Ui.lp(Ui.dp(c, 50), Ui.dp(c, 50)));
                cell.addView(Ui.space(c, 3));
                TextView lbl = Ui.textCenter(c, GlyphView.PRODUCT_ICON_LABELS[idx], 8.6f, Ui.INK_SOFT);
                lbl.setMaxLines(1);
                lbl.setEllipsize(TextUtils.TruncateAt.END);
                cell.addView(lbl, Ui.lpMatchWrap());
                cell.setOnClickListener(v -> {
                    iconSel[0] = ic;
                    for (int j = 0; j < GlyphView.PRODUCT_ICONS.length; j++) {
                        styleIconCell(iconWraps.get(j), GlyphView.PRODUCT_ICONS[j].equals(iconSel[0]));
                    }
                });
                iconRow.addView(cell, cellLp);
            }
            col.addView(iconRow, Ui.lpMatchWrap());
        }
        for (int j = 0; j < GlyphView.PRODUCT_ICONS.length; j++) {
            styleIconCell(iconWraps.get(j), GlyphView.PRODUCT_ICONS[j].equals(iconSel[0]));
        }
        col.addView(Ui.space(c, 12));

        LinearLayout btns = Ui.row(c);
        TextView cancel = Ui.lightButton(c, "Cancelar", v -> {});
        btns.addView(cancel);
        btns.addView(new Space(c), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView save = Ui.darkButton(c, isNew ? "Agregar producto" : "Guardar cambios", v -> {});
        btns.addView(save);
        col.addView(btns, Ui.lpMatchWrap());

        final Dialog dlg = Ui.sheet(host, card, false);
        close.setOnClickListener(v -> dlg.dismiss());
        cancel.setOnClickListener(v -> dlg.dismiss());
        save.setOnClickListener(v -> {
            String name = Ui.str(nameEdit);
            if (name.isEmpty()) {
                host.toast("Escribe el nombre del producto");
                return;
            }
            int cents = Ui.parsePrice(Ui.str(priceEdit));
            if (cents < 0) {
                host.toast("Escribe un precio válido (ej. 1.50)");
                return;
            }
            String unit = Ui.str(unitEdit);
            if (unit.isEmpty()) unit = "Bandeja";
            double price = cents / 100.0;
            hideKeyboard(card);
            if (isNew) {
                store.addProduct(name, price, unit, catSel[0], iconSel[0]);
                host.toast("Producto agregado: " + name);
            } else {
                store.updateProduct(existing.id, name, price, unit, catSel[0], iconSel[0]);
                host.toast("Producto actualizado");
            }
            dlg.dismiss();
            host.vibrate(14);
            refresh();
        });
        dlg.show();
    }

    private void styleSelectChip(TextView tv, boolean selected) {
        tv.setTextColor(selected ? Ui.NEON : Ui.INK);
        GradientDrawable g;
        if (selected) {
            g = Ui.gradient(new int[]{Ui.DARK_PILL_2, Ui.DARK_PILL}, 100, 1.2f, 0x99A8FF7A,
                    tv.getContext(), GradientDrawable.Orientation.TOP_BOTTOM);
        } else {
            g = Ui.gradient(new int[]{0xE6FFFFFF, 0xC8D7F5DF}, 100, 1, 0x99FFFFFF,
                    tv.getContext(), GradientDrawable.Orientation.TOP_BOTTOM);
        }
        tv.setBackground(Ui.ripple(g, 0x4406150F));
    }

    private void styleIconCell(FrameLayout wrap, boolean selected) {
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(selected ? 0xFFD9FFAF : 0xCCFFFFFF);
        bg.setStroke(Ui.dp(c, selected ? 2.2f : 1f), selected ? 0xFF0B5A3C : 0x44FFFFFF);
        wrap.setBackground(bg);
    }

    // ------------------------------------------------------------------
    // Categorías
    // ------------------------------------------------------------------

    private void showCategoryNameDialog(Category existing) {
        final boolean isNew = existing == null;
        GlassView card = Ui.sheetCard(c);
        card.setRadius(28);
        LinearLayout col = Ui.column(c);
        col.addView(Ui.text(c, isNew ? "Nueva categoría" : "Renombrar categoría", 18f, Ui.INK));
        col.addView(Ui.space(c, 10));
        col.addView(fieldLabel("Nombre"));
        col.addView(Ui.space(c, 5));
        EditText nameEdit = Ui.edit(c, "Ej. Frutas tropicales", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        nameEdit.setFilters(new InputFilter[]{new InputFilter.LengthFilter(28)});
        if (existing != null) nameEdit.setText(existing.name);
        col.addView(nameEdit, Ui.lpMatchWrap());
        col.addView(Ui.space(c, 14));
        LinearLayout btns = Ui.row(c);
        TextView cancel = Ui.lightButton(c, "Cancelar", v -> {});
        btns.addView(cancel);
        btns.addView(new Space(c), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView save = Ui.darkButton(c, isNew ? "Agregar" : "Guardar", v -> {});
        btns.addView(save);
        col.addView(btns, Ui.lpMatchWrap());
        card.addView(col, Ui.lpMatchWrap());
        final Dialog dlg = Ui.sheet(host, card, true);
        cancel.setOnClickListener(v -> dlg.dismiss());
        save.setOnClickListener(v -> {
            String name = Ui.str(nameEdit);
            if (name.isEmpty()) {
                host.toast("Escribe el nombre de la categoría");
                return;
            }
            for (Category cat : store.categories()) {
                if ((existing == null || cat.id != existing.id) && cat.name.equalsIgnoreCase(name)) {
                    host.toast("Ya existe una categoría con ese nombre");
                    return;
                }
            }
            hideKeyboard(card);
            if (isNew) {
                long id = store.addCategory(name);
                if (selectedCategory == 0) selectedCategory = id;
                host.toast("Categoría agregada");
            } else {
                store.renameCategory(existing.id, name);
                host.toast("Categoría renombrada");
            }
            dlg.dismiss();
            host.vibrate(12);
            refresh();
        });
        dlg.show();
    }

    private void showCategoriesDialog() {
        final List<Category> cats = store.categories();
        GlassView card = Ui.sheetCard(c);
        card.setRadius(28);
        LinearLayout col = Ui.column(c);
        LinearLayout titleRow = Ui.row(c);
        LinearLayout tcol = Ui.column(c);
        tcol.addView(Ui.text(c, "Categorías", 18f, Ui.INK));
        tcol.addView(Ui.space(c, 2));
        tcol.addView(Ui.text(c, "El orden de aquí es el orden del catálogo", 10.2f, Ui.INK_SOFT));
        titleRow.addView(tcol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        FrameLayout close = Ui.iconButton(c, "close", 32, Ui.INK, 0xFFE8F7E4, v -> {});
        titleRow.addView(close);
        col.addView(titleRow, Ui.lpMatchWrap());
        col.addView(Ui.space(c, 10));

        ScrollView sv = new ScrollView(c);
        sv.setVerticalScrollBarEnabled(false);
        int listH = (int) (c.getResources().getDisplayMetrics().heightPixels * 0.48f);
        LinearLayout rows = Ui.column(c);
        sv.addView(rows, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        if (cats.isEmpty()) {
            TextView none = Ui.textCenter(c, "Aún no hay categorías.\nCrea la primera para organizar tus productos.", 10.5f, Ui.INK_SOFT);
            none.setPadding(0, Ui.dp(c, 22), 0, Ui.dp(c, 22));
            rows.addView(none, Ui.lpMatchWrap());
        }
        for (int i = 0; i < cats.size(); i++) {
            final Category cat = cats.get(i);
            final int idx = i;
            final int total = cats.size();
            final int count = store.categoryProductCount(cat.id);
            GlassView rowCard = new GlassView(c);
            rowCard.setRadius(16);
            rowCard.setGlassColors(0xE6FFFFFF, 0xCCD7F5DF);
            rowCard.setPadding(Ui.dp(c, 11), Ui.dp(c, 8), Ui.dp(c, 9), Ui.dp(c, 8));
            LinearLayout box = Ui.column(c);
            LinearLayout info = Ui.row(c);
            LinearLayout infoCol = Ui.column(c);
            TextView nm = Ui.text(c, cat.name, 13f, Ui.INK);
            nm.setSingleLine(true);
            nm.setEllipsize(TextUtils.TruncateAt.END);
            TextView ct = Ui.text(c, count + (count == 1 ? " producto" : " productos"), 10f, Ui.INK_MUTE);
            infoCol.addView(nm, Ui.lpMatchWrap());
            infoCol.addView(Ui.space(c, 2));
            infoCol.addView(ct, Ui.lpMatchWrap());
            info.addView(infoCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            box.addView(info, Ui.lpMatchWrap());
            box.addView(Ui.space(c, 6));

            LinearLayout row = Ui.row(c);
            row.setGravity(Gravity.END);
            FrameLayout up = Ui.iconButton(c, "arrow_up", 44, Ui.INK, 0xCCFFFFFF, v -> {
                if (idx > 0) {
                    store.moveCategory(cat.id, -1);
                    host.vibrate(10);
                    refresh();
                    rebuildCategoriesDialog(card);
                }
            });
            if (idx == 0) up.setAlpha(0.3f);
            row.addView(up);
            row.addView(Ui.space(c, 5));
            FrameLayout down = Ui.iconButton(c, "arrow_down", 44, Ui.INK, 0xCCFFFFFF, v -> {
                if (idx < total - 1) {
                    store.moveCategory(cat.id, 1);
                    host.vibrate(10);
                    refresh();
                    rebuildCategoriesDialog(card);
                }
            });
            if (idx >= total - 1) down.setAlpha(0.3f);
            row.addView(down);
            row.addView(Ui.space(c, 5));
            row.addView(Ui.iconButton(c, "edit", 44, Ui.NEON, 0xFF0B5A3C, v -> {
                Dialog owner = findOwnerDialog(card);
                if (owner != null) owner.dismiss();
                showCategoryNameDialog(cat);
            }));
            row.addView(Ui.space(c, 5));
            FrameLayout del = Ui.iconButton(c, "trash", 44, 0xFFB3261E, 0x33B3261E, v -> {
                if (count > 0) {
                    host.toast("Solo se pueden borrar categorías vacías");
                } else {
                    Dialog owner = findOwnerDialog(card);
                    if (owner != null) owner.dismiss();
                    store.deleteCategory(cat.id);
                    host.vibrate(14);
                    host.toast("Categoría eliminada");
                    refresh();
                    showCategoriesDialog();
                }
            });
            if (count > 0) del.setAlpha(0.45f);
            row.addView(del);
            box.addView(row, Ui.lpMatchWrap());
            rowCard.addView(box, Ui.lpMatchWrap());
            LinearLayout.LayoutParams rlp = Ui.lpMatchWrap();
            rlp.setMargins(0, Ui.dp(c, 3), 0, Ui.dp(c, 3));
            rows.addView(rowCard, rlp);
        }
        col.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, listH));
        col.addView(Ui.space(c, 10));
        LinearLayout btns = Ui.row(c);
        TextView add = Ui.darkButton(c, "+ Nueva categoría", v -> {
            Dialog owner = findOwnerDialog(card);
            if (owner != null) owner.dismiss();
            showCategoryNameDialog(null);
        });
        btns.addView(add);
        btns.addView(new Space(c), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView done = Ui.lightButton(c, "Listo", v -> {});
        btns.addView(done);
        col.addView(btns, Ui.lpMatchWrap());
        card.addView(col, Ui.lpMatchWrap());

        final Dialog dlg = Ui.sheet(host, card, true);
        card.setTag(dlg);
        close.setOnClickListener(v -> { dlg.dismiss(); refresh(); });
        done.setOnClickListener(v -> { dlg.dismiss(); refresh(); });
        dlg.show();
    }

    private Dialog findOwnerDialog(View v) {
        Object tag = v.getTag();
        return tag instanceof Dialog ? (Dialog) tag : null;
    }

    private void rebuildCategoriesDialog(GlassView card) {
        // Cierra el diálogo actual y lo reconstruye con el nuevo orden.
        Dialog owner = findOwnerDialog(card);
        if (owner != null) owner.dismiss();
        showCategoriesDialog();
    }

    // ------------------------------------------------------------------
    // Auxiliares
    // ------------------------------------------------------------------

    private TextView fieldLabel(String text) {
        TextView tv = Ui.text(c, text, 10.5f, Ui.INK_MUTE);
        tv.setLetterSpacing(0.06f);
        return tv;
    }

    private void hideKeyboard(View v) {
        try {
            InputMethodManager imm = (InputMethodManager) c.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
        } catch (Exception ignored) {}
    }
}
