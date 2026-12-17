package com.puestointeligente.app;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Space;
import android.widget.TextView;

import com.puestointeligente.app.Models.Photo;

import java.util.List;

/** Galería privada: miniaturas descifradas bajo demanda y visor con eliminación. */
public class PhotosScreen {
    private final MainActivity host;
    private final Context c;
    private final Store store = Store.get();

    private final LinearLayout root;
    private final TextView countLabel;
    private final LinearLayout gridBox;

    public PhotosScreen(MainActivity host) {
        this.host = host;
        this.c = host;
        root = Ui.column(c);
        root.setLayoutParams(Ui.lpMatch());
        root.setPadding(Ui.dp(c, 12), Ui.dp(c, 10), Ui.dp(c, 12), 0);

        LinearLayout titleRow = Ui.row(c);
        LinearLayout titleCol = Ui.column(c);
        TextView title = Ui.text(c, "Fotos privadas", 24f, Ui.NEON);
        TextView sub = Ui.text(c, "Cámara propia · cifradas en tu teléfono", 9.5f, Ui.NEON_DIM);
        titleCol.addView(title);
        titleCol.addView(Ui.space(c, 3));
        titleCol.addView(sub);
        titleRow.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        FrameLayout topCam = Ui.iconButton(c, "camera", 40, Ui.INK, 0xE6FFFFFF, v -> host.openCamera());
        titleRow.addView(topCam);
        root.addView(titleRow, Ui.lpMatchWrap());
        root.addView(Ui.space(c, 10));

        // Tarjeta de privacidad
        GlassView privacy = new GlassView(c);
        privacy.setRadius(22);
        privacy.setGlassColors(0xF2F7FFF2, 0xE0D3F4DD);
        privacy.setPadding(Ui.dp(c, 12), Ui.dp(c, 11), Ui.dp(c, 12), Ui.dp(c, 11));
        LinearLayout prow = Ui.row(c);
        FrameLayout shieldWrap = new FrameLayout(c);
        GradientDrawable sg = new GradientDrawable();
        sg.setShape(GradientDrawable.OVAL);
        sg.setColor(0xFF0B5A3C);
        shieldWrap.setBackground(sg);
        shieldWrap.addView(new GlyphView(c, "shield", 21, Ui.NEON),
                new FrameLayout.LayoutParams(Ui.dp(c, 21), Ui.dp(c, 21), Gravity.CENTER));
        prow.addView(shieldWrap, Ui.lp(Ui.dp(c, 38), Ui.dp(c, 38)));
        LinearLayout pcol = Ui.column(c);
        TextView ptitle = Ui.text(c, "Privacidad real", 11.5f, Ui.INK);
        TextView pdesc = Ui.text(c, "Cifradas con AES-256 y guardadas solo dentro de la app. No van a la galería, no se respaldan y no se suben a internet.", 9.3f, Ui.INK_SOFT);
        pdesc.setLineSpacing(0, 1.08f);
        pcol.addView(ptitle);
        pcol.addView(Ui.space(c, 3));
        pcol.addView(pdesc);
        LinearLayout.LayoutParams pclp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        pclp.setMargins(Ui.dp(c, 10), 0, 0, 0);
        prow.addView(pcol, pclp);
        privacy.addView(prow, Ui.lpMatchWrap());
        root.addView(privacy, Ui.lpMatchWrap());
        root.addView(Ui.space(c, 9));

        // Botón de cámara
        GlassView camBtn = new GlassView(c);
        camBtn.setRadius(24);
        camBtn.setGlassColors(Ui.GLASS_DARK_TOP, Ui.GLASS_DARK_BOTTOM);
        camBtn.setInteractive(true);
        camBtn.setPadding(Ui.dp(c, 16), Ui.dp(c, 12), Ui.dp(c, 16), Ui.dp(c, 12));
        LinearLayout camRow = Ui.row(c);
        camRow.addView(new GlyphView(c, "camera", 21, Ui.NEON));
        TextView camLabel = Ui.text(c, "Abrir cámara privada", 13f, Ui.NEON);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clp.setMargins(Ui.dp(c, 10), 0, 0, 0);
        camRow.addView(camLabel, clp);
        camRow.addView(new GlyphView(c, "chevron_right", 18, Ui.NEON));
        camBtn.addView(camRow, Ui.lpMatchWrap());
        camBtn.setOnClickListener(v -> {
            host.vibrate(12);
            host.openCamera();
        });
        root.addView(camBtn, Ui.lpMatchWrap());
        root.addView(Ui.space(c, 10));

        LinearLayout countRow = Ui.row(c);
        countLabel = Ui.text(c, "0 fotos", 10f, Ui.NEON_DIM);
        countLabel.setLetterSpacing(0.08f);
        countRow.addView(countLabel);
        root.addView(countRow, Ui.lpMatchWrap());
        root.addView(Ui.space(c, 4));

        ScrollView sv = new ScrollView(c);
        sv.setFillViewport(true);
        sv.setClipToPadding(false);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.setVerticalScrollBarEnabled(false);
        gridBox = Ui.column(c);
        gridBox.setPadding(0, Ui.dp(c, 2), 0, Ui.dp(c, 16));
        sv.addView(gridBox, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        refresh();
    }

    public View view() { return root; }

    public void refresh() {
        List<Photo> photos = store.photos();
        countLabel.setText(photos.size() + (photos.size() == 1 ? " FOTO PRIVADA" : " FOTOS PRIVADAS"));
        gridBox.removeAllViews();
        if (photos.isEmpty()) {
            GlassView empty = Ui.sheetCard(c);
            empty.setRadius(24);
            empty.setPadding(Ui.dp(c, 18), Ui.dp(c, 26), Ui.dp(c, 18), Ui.dp(c, 24));
            LinearLayout col = Ui.column(c);
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            FrameLayout ic = new FrameLayout(c);
            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.OVAL);
            bg.setColor(0xFF0B5A3C);
            ic.setBackground(bg);
            ic.addView(new GlyphView(c, "camera", 28, Ui.NEON),
                    new FrameLayout.LayoutParams(Ui.dp(c, 28), Ui.dp(c, 28), Gravity.CENTER));
            col.addView(ic, Ui.lp(Ui.dp(c, 58), Ui.dp(c, 58)));
            col.addView(Ui.space(c, 12));
            TextView t = Ui.textCenter(c, "Aún no hay fotos privadas", 13f, Ui.INK);
            TextView d = Ui.textCenter(c, "Toma fotos de tu mercadería o de tus pedidos. Se guardan cifradas aquí mismo y solo tú puedes verlas.", 10f, Ui.INK_SOFT);
            d.setLineSpacing(0, 1.1f);
            col.addView(t);
            col.addView(Ui.space(c, 6));
            col.addView(d);
            col.addView(Ui.space(c, 14));
            TextView open = Ui.darkButton(c, "Abrir cámara", v -> host.openCamera());
            col.addView(open);
            empty.addView(col, Ui.lpMatchWrap());
            LinearLayout.LayoutParams elp = Ui.lpMatchWrap();
            elp.setMargins(0, Ui.dp(c, 8), 0, 0);
            gridBox.addView(empty, elp);
            return;
        }

        int widthPx = c.getResources().getDisplayMetrics().widthPixels;
        int cellPx = (widthPx - Ui.dp(c, 24) - Ui.dp(c, 24)) / 3;
        int rowIndex = 0;
        while (rowIndex < photos.size()) {
            LinearLayout row = Ui.row(c);
            row.setGravity(Gravity.TOP);
            for (int col = 0; col < 3; col++) {
                int idx = rowIndex + col;
                LinearLayout.LayoutParams cellLp = new LinearLayout.LayoutParams(0, cellPx, 1f);
                cellLp.setMargins(Ui.dp(c, 3), Ui.dp(c, 3), Ui.dp(c, 3), Ui.dp(c, 3));
                if (idx < photos.size()) {
                    row.addView(photoCell(photos.get(idx), cellPx), cellLp);
                } else {
                    row.addView(new Space(c), cellLp);
                }
            }
            rowIndex += 3;
            gridBox.addView(row, Ui.lpMatchWrap());
        }
    }

    private View photoCell(Photo photo, int sizePx) {
        FrameLayout cell = new FrameLayout(c);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(Ui.dp(c, 18));
        bg.setColor(0x3306150F);
        bg.setStroke(Ui.dp(c, 1f), 0x55FFFFFF);
        cell.setBackground(bg);
        cell.setClipToOutline(true);
        cell.setElevation(Ui.dp(c, 1));

        FrameLayout placeholder = new FrameLayout(c);
        GlyphView ph = new GlyphView(c, "image", 26, 0x88EDFFE2);
        placeholder.addView(ph, new FrameLayout.LayoutParams(Ui.dp(c, 26), Ui.dp(c, 26), Gravity.CENTER));
        cell.addView(placeholder, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        ImageView iv = new ImageView(c);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setTag(photo.filename);
        cell.addView(iv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        final String filename = photo.filename;
        PhotoStore.IO.execute(() -> {
            final Bitmap bmp = PhotoStore.loadThumb(c.getApplicationContext(), filename);
            if (bmp == null) return;
            PhotoStore.MAIN.post(() -> {
                if (filename.equals(iv.getTag())) {
                    iv.setImageBitmap(bmp);
                    placeholder.setVisibility(View.GONE);
                }
            });
        });

        cell.setOnClickListener(v -> {
            host.vibrate(8);
            openViewer(photo);
        });
        return cell;
    }

    private void openViewer(Photo photo) {
        GlassView card = Ui.sheetCard(c);
        card.setRadius(28);
        card.setPadding(Ui.dp(c, 14), Ui.dp(c, 14), Ui.dp(c, 14), Ui.dp(c, 12));
        LinearLayout col = Ui.column(c);

        LinearLayout top = Ui.row(c);
        LinearLayout info = Ui.column(c);
        TextView title = Ui.text(c, "Foto privada", 16f, Ui.INK);
        TextView date = Ui.text(c, Ui.dateShort(photo.createdAt), 9f, Ui.INK_MUTE);
        info.addView(title);
        info.addView(Ui.space(c, 2));
        info.addView(date);
        top.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        FrameLayout closeX = Ui.iconButton(c, "close", 34, Ui.INK, 0xFFE8F7E4, v -> {
            // se asigna luego de crear el diálogo
        });
        top.addView(closeX);
        col.addView(top, Ui.lpMatchWrap());
        col.addView(Ui.space(c, 10));

        FrameLayout imageWrap = new FrameLayout(c);
        GradientDrawable ibg = new GradientDrawable();
        ibg.setCornerRadius(Ui.dp(c, 20));
        ibg.setColor(0xFF031A12);
        imageWrap.setBackground(ibg);
        imageWrap.setClipToOutline(true);
        int maxH = (int) (c.getResources().getDisplayMetrics().heightPixels * 0.58f);
        imageWrap.setMinimumHeight(Ui.dp(c, 220));
        ImageView iv = new ImageView(c);
        iv.setAdjustViewBounds(true);
        iv.setMaxHeight(maxH);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setMinimumHeight(Ui.dp(c, 220));
        imageWrap.addView(iv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView loading = Ui.textCenter(c, "Descifrando…", 10f, Ui.NEON_DIM);
        imageWrap.addView(loading, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        col.addView(imageWrap, Ui.lpMatchWrap());
        col.addView(Ui.space(c, 10));

        LinearLayout actions = Ui.row(c);
        TextView deleteBtn = Ui.textCenter(c, "Eliminar", 12f, 0xFFFFFFFF);
        deleteBtn.setPadding(Ui.dp(c, 18), Ui.dp(c, 12), Ui.dp(c, 18), Ui.dp(c, 12));
        deleteBtn.setBackground(Ui.ripple(Ui.pill(Ui.DANGER, 1, 0x44FFFFFF, c), 0x44FFFFFF));
        actions.addView(deleteBtn);
        actions.addView(new Space(c), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView closeBtn = Ui.darkButton(c, "Cerrar", v -> {});
        actions.addView(closeBtn);
        col.addView(actions, Ui.lpMatchWrap());

        card.addView(col, Ui.lpMatchWrap());
        final Dialog dialog = Ui.sheet(host, card, true);
        closeX.setOnClickListener(v -> dialog.dismiss());
        closeBtn.setOnClickListener(v -> dialog.dismiss());

        deleteBtn.setOnClickListener(v -> {
            host.vibrate(12);
            confirmDelete(photo, dialog);
        });

        final String filename = photo.filename;
        PhotoStore.IO.execute(() -> {
            final Bitmap bmp = PhotoStore.loadFull(c.getApplicationContext(), filename);
            PhotoStore.MAIN.post(() -> {
                if (!dialog.isShowing()) return;
                loading.setVisibility(View.GONE);
                if (bmp != null) {
                    iv.setImageBitmap(bmp);
                } else {
                    loading.setVisibility(View.VISIBLE);
                    loading.setText("No se pudo descifrar esta foto.");
                }
            });
        });

        dialog.show();
    }

    private void confirmDelete(Photo photo, Dialog viewer) {
        GlassView card = Ui.sheetCard(c);
        card.setRadius(28);
        LinearLayout col = Ui.column(c);
        TextView title = Ui.text(c, "¿Eliminar esta foto?", 18f, Ui.INK);
        TextView desc = Ui.text(c, "Se borrará para siempre de este teléfono. Esta acción no se puede deshacer.", 11f, Ui.INK_SOFT);
        desc.setLineSpacing(0, 1.1f);
        col.addView(title);
        col.addView(Ui.space(c, 8));
        col.addView(desc);
        col.addView(Ui.space(c, 16));
        LinearLayout row = Ui.row(c);
        TextView cancel = Ui.lightButton(c, "Cancelar", v -> {});
        row.addView(cancel);
        row.addView(new Space(c), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView del = Ui.textCenter(c, "Eliminar", 12.5f, 0xFFFFFFFF);
        del.setPadding(Ui.dp(c, 18), Ui.dp(c, 11), Ui.dp(c, 18), Ui.dp(c, 11));
        del.setBackground(Ui.ripple(Ui.pill(Ui.DANGER, 1, 0x44FFFFFF, c), 0x44FFFFFF));
        row.addView(del);
        col.addView(row, Ui.lpMatchWrap());
        card.addView(col, Ui.lpMatchWrap());
        final Dialog dlg = Ui.sheet(host, card, true);
        cancel.setOnClickListener(v -> dlg.dismiss());
        del.setOnClickListener(v -> {
            dlg.dismiss();
            if (viewer != null && viewer.isShowing()) viewer.dismiss();
            PhotoStore.IO.execute(() -> {
                PhotoStore.deleteFile(c.getApplicationContext(), photo.filename);
                store.deletePhotoRow(photo.id);
                PhotoStore.MAIN.post(() -> {
                    host.vibrate(16);
                    host.toast("Foto eliminada");
                    refresh();
                });
            });
        });
        dlg.show();
    }
}
