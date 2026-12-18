package com.puestointeligente.app;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaPlayer;
import android.net.Uri;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.MediaController;
import android.widget.ScrollView;
import android.widget.Space;
import android.widget.TextView;
import android.widget.VideoView;

import com.puestointeligente.app.Models.Photo;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Galería privada: fotos y videos guardados solo en la app, importación desde el teléfono y borrado de originales. */
public class PhotosScreen {
    private final MainActivity host;
    private final Context c;
    private final Store store = Store.get();
    private final Prefs prefs = Prefs.get();

    private final LinearLayout root;
    private final TextView countLabel;
    private final LinearLayout gridBox;
    private boolean importing = false;

    public PhotosScreen(MainActivity host) {
        this.host = host;
        this.c = host;
        root = Ui.column(c);
        root.setLayoutParams(Ui.lpMatch());
        root.setPadding(Ui.dp(c, 12), Ui.dp(c, 10), Ui.dp(c, 12), 0);

        LinearLayout titleCol = Ui.column(c);
        TextView title = Ui.text(c, "Fotos y videos privados", 24f, Ui.NEON);
        TextView sub = Ui.text(c, "Cámara propia e importados · privados en tu teléfono", 10.5f, Ui.NEON_DIM);
        titleCol.addView(title);
        titleCol.addView(Ui.space(c, 3));
        titleCol.addView(sub);
        root.addView(titleCol, Ui.lpMatchWrap());
        root.addView(Ui.space(c, 10));

        // Tarjeta de privacidad
        GlassView privacy = new GlassView(c);
        privacy.setRadius(22);
        privacy.setGlassColors(0xF2F7FFF2, 0xE0D3F4DD);
        privacy.setPadding(Ui.dp(c, 13), Ui.dp(c, 12), Ui.dp(c, 13), Ui.dp(c, 12));
        LinearLayout prow = Ui.row(c);
        FrameLayout shieldWrap = new FrameLayout(c);
        GradientDrawable sg = new GradientDrawable();
        sg.setShape(GradientDrawable.OVAL);
        sg.setColor(0xFF0B5A3C);
        shieldWrap.setBackground(sg);
        shieldWrap.addView(new GlyphView(c, "shield", 23, Ui.NEON),
                new FrameLayout.LayoutParams(Ui.dp(c, 23), Ui.dp(c, 23), Gravity.CENTER));
        prow.addView(shieldWrap, Ui.lp(Ui.dp(c, 42), Ui.dp(c, 42)));
        LinearLayout pcol = Ui.column(c);
        TextView ptitle = Ui.text(c, prefs.lockEnabled() ? "Privados y bajo llave" : "Privados en tu teléfono", 12.5f, Ui.INK);
        String ptext = prefs.lockEnabled()
                ? "Se guardan solo dentro de la app: no van a la galería, no se respaldan y no se suben a internet. Para entrar aquí se pide tu huella, rostro o bloqueo del teléfono."
                : "Se guardan solo dentro de la app: no van a la galería, no se respaldan y no se suben a internet. Activa el candado en Ajustes para protegerlos con tu bloqueo del teléfono.";
        TextView pdesc = Ui.text(c, ptext, 10.3f, Ui.INK_SOFT);
        pdesc.setLineSpacing(0, 1.1f);
        pcol.addView(ptitle);
        pcol.addView(Ui.space(c, 3));
        pcol.addView(pdesc);
        LinearLayout.LayoutParams pclp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        pclp.setMargins(Ui.dp(c, 11), 0, 0, 0);
        prow.addView(pcol, pclp);
        privacy.addView(prow, Ui.lpMatchWrap());
        root.addView(privacy, Ui.lpMatchWrap());
        root.addView(Ui.space(c, 10));

        // Acciones principales: cámara e importar (sin botones repetidos)
        LinearLayout actions = Ui.row(c);
        View camBtn = actionButton("Abrir cámara", "camera", true, v -> {
            host.vibrate(12);
            host.openCamera();
        });
        View importBtn = actionButton("Importar", "gallery", false, v -> {
            host.vibrate(12);
            host.pickMedia();
        });
        actions.addView(camBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        actions.addView(Ui.space(c, 10));
        actions.addView(importBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(actions, Ui.lpMatchWrap());
        root.addView(Ui.space(c, 10));

        LinearLayout countRow = Ui.row(c);
        countLabel = Ui.text(c, "0 FOTOS Y VIDEOS", 11.5f, Ui.NEON_DIM);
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

    private View actionButton(String label, String glyph, boolean dark, View.OnClickListener click) {
        GlassView btn = new GlassView(c);
        btn.setRadius(22);
        if (dark) btn.setGlassColors(Ui.GLASS_DARK_TOP, Ui.GLASS_DARK_BOTTOM);
        else btn.setGlassColors(0xF2F7FFF2, 0xE0D3F4DD);
        btn.setInteractive(true);
        btn.setPadding(Ui.dp(c, 13), Ui.dp(c, 13), Ui.dp(c, 13), Ui.dp(c, 13));
        LinearLayout row = Ui.row(c);
        row.setGravity(Gravity.CENTER);
        int ink = dark ? Ui.NEON : Ui.INK;
        row.addView(new GlyphView(c, glyph, 22, ink));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(Ui.dp(c, 8), 0, 0, 0);
        TextView tv = Ui.text(c, label, 14f, ink);
        tv.setSingleLine(true);
        row.addView(tv, lp);
        btn.addView(row, Ui.lpWrap());
        btn.setOnClickListener(click);
        btn.setMinimumHeight(Ui.dp(c, 56));
        return btn;
    }

    public void refresh() {
        List<Photo> photos = store.photos();
        int videos = 0;
        for (Photo p : photos) if (p.isVideo()) videos++;
        int images = photos.size() - videos;
        if (photos.isEmpty()) {
            countLabel.setText("0 FOTOS Y VIDEOS");
        } else if (images == 0) {
            countLabel.setText(videos + (videos == 1 ? " VIDEO" : " VIDEOS"));
        } else if (videos == 0) {
            countLabel.setText(images + (images == 1 ? " FOTO" : " FOTOS"));
        } else {
            countLabel.setText(images + (images == 1 ? " FOTO" : " FOTOS") + " Y " + videos
                    + (videos == 1 ? " VIDEO" : " VIDEOS"));
        }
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
            TextView t = Ui.textCenter(c, "Aún no hay fotos ni videos privados", 14f, Ui.INK);
            TextView d = Ui.textCenter(c, "Toma fotos o videos con la cámara de arriba, o importa los que ya tengas en tu teléfono. Se guardan aquí mismo, fuera de tu galería, y solo se abren desde esta app.", 11f, Ui.INK_SOFT);
            d.setLineSpacing(0, 1.1f);
            col.addView(t);
            col.addView(Ui.space(c, 6));
            col.addView(d);
            empty.addView(col, Ui.lpMatchWrap());
            LinearLayout.LayoutParams elp = Ui.lpMatchWrap();
            elp.setMargins(0, Ui.dp(c, 8), 0, 0);
            gridBox.addView(empty, elp);
            return;
        }

        int widthPx = c.getResources().getDisplayMetrics().widthPixels;
        int cellPx = Math.max(Ui.dp(c, 84), (widthPx - Ui.dp(c, 24) - Ui.dp(c, 18)) / 3);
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

    private static String formatDuration(long ms) {
        long totalSec = Math.max(0, ms / 1000L);
        return String.format(Locale.US, "%d:%02d", totalSec / 60, totalSec % 60);
    }

    private View photoCell(Photo photo, int sizePx) {
        FrameLayout cell = new FrameLayout(c);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(Ui.dp(c, 18));
        bg.setColor(0xFF062017);
        bg.setStroke(Ui.dp(c, 1f), 0x55FFFFFF);
        cell.setBackground(bg);
        cell.setClipToOutline(true);
        cell.setElevation(Ui.dp(c, 1));

        FrameLayout placeholder = new FrameLayout(c);
        int phColor = photo.isVideo() ? 0x88A8FF7A : 0x88EDFFE2;
        placeholder.addView(new GlyphView(c, photo.isVideo() ? "video" : "image", 25, phColor),
                new FrameLayout.LayoutParams(Ui.dp(c, 25), Ui.dp(c, 25), Gravity.CENTER));
        cell.addView(placeholder, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        ImageView iv = new ImageView(c);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setTag(photo.filename);
        cell.addView(iv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        if (photo.isVideo()) {
            LinearLayout badge = Ui.row(c);
            badge.setGravity(Gravity.CENTER_VERTICAL);
            GradientDrawable bbg = new GradientDrawable();
            bbg.setCornerRadius(Ui.dp(c, 10));
            bbg.setColor(0xB3000000);
            badge.setBackground(bbg);
            badge.setPadding(Ui.dp(c, 6), Ui.dp(c, 3), Ui.dp(c, 7), Ui.dp(c, 3));
            badge.addView(new GlyphView(c, "play", 9, Ui.NEON),
                    Ui.lp(Ui.dp(c, 9), Ui.dp(c, 9)));
            TextView dur = Ui.text(c, formatDuration(photo.durationMs), 9.8f, 0xFFFFFFFF);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            dlp.setMargins(Ui.dp(c, 4), 0, 0, 0);
            badge.addView(dur, dlp);
            FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.START);
            blp.setMargins(Ui.dp(c, 6), 0, 0, Ui.dp(c, 6));
            cell.addView(badge, blp);
        }

        final String filename = photo.filename;
        PhotoStore.IO.execute(() -> {
            final Bitmap bmp = PhotoStore.loadThumb(c.getApplicationContext(), photo);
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
        final boolean isVideo = photo.isVideo();
        GlassView card = Ui.sheetCard(c);
        card.setRadius(28);
        card.setPadding(Ui.dp(c, 14), Ui.dp(c, 14), Ui.dp(c, 14), Ui.dp(c, 12));
        LinearLayout col = Ui.column(c);

        LinearLayout top = Ui.row(c);
        LinearLayout info = Ui.column(c);
        TextView title = Ui.text(c, isVideo ? "Video privado" : "Foto privada", 16f, Ui.INK);
        String metaText = Ui.dateShort(photo.createdAt);
        if (isVideo && photo.durationMs > 0) metaText = formatDuration(photo.durationMs) + " · " + metaText;
        TextView date = Ui.text(c, metaText, 9f, Ui.INK_MUTE);
        info.addView(title);
        info.addView(Ui.space(c, 2));
        info.addView(date);
        top.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        FrameLayout closeX = Ui.iconButton(c, "close", 34, Ui.INK, 0xFFE8F7E4, v -> {});
        top.addView(closeX);
        col.addView(top, Ui.lpMatchWrap());
        col.addView(Ui.space(c, 10));

        final int screenH = c.getResources().getDisplayMetrics().heightPixels;
        FrameLayout imageWrap = new FrameLayout(c);
        GradientDrawable ibg = new GradientDrawable();
        ibg.setCornerRadius(Ui.dp(c, 20));
        ibg.setColor(0xFF031A12);
        imageWrap.setBackground(ibg);
        imageWrap.setClipToOutline(true);
        int maxH = (int) (screenH * (isVideo ? 0.46f : 0.58f));
        imageWrap.setMinimumHeight(Ui.dp(c, isVideo ? 190 : 220));
        final TextView loading = Ui.textCenter(c, isVideo ? "Abriendo video…" : "Abriendo foto…", 11f, Ui.NEON_DIM);

        final File videoTmp;
        if (isVideo) {
            File tmp = null;
            try {
                tmp = File.createTempFile("view", ".mp4", c.getCacheDir());
            } catch (Exception ignored) {}
            videoTmp = tmp;
            imageWrap.addView(loading, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
            LinearLayout.LayoutParams iwlp = Ui.lpMatchWrap();
            if (isVideo) {
                // Altura fija para que los controles del video se vean bien en cualquier teléfono.
                iwlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        Math.min(maxH, (int) (c.getResources().getDisplayMetrics().widthPixels * 0.62f)));
            }
            col.addView(imageWrap, iwlp);
        } else {
            videoTmp = null;
            ImageView iv = new ImageView(c);
            iv.setAdjustViewBounds(true);
            iv.setMaxHeight(maxH);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            iv.setMinimumHeight(Ui.dp(c, 220));
            imageWrap.addView(iv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            imageWrap.addView(loading, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
            col.addView(imageWrap, Ui.lpMatchWrap());

            final String filename = photo.filename;
            PhotoStore.IO.execute(() -> {
                final Bitmap bmp = PhotoStore.loadFull(c.getApplicationContext(), filename);
                PhotoStore.MAIN.post(() -> {
                    loading.setVisibility(View.GONE);
                    if (bmp != null) {
                        iv.setImageBitmap(bmp);
                    } else {
                        loading.setVisibility(View.VISIBLE);
                        loading.setText("No se pudo abrir esta foto.");
                    }
                });
            });
        }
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
        Ui.onDismiss(dialog, () -> {
            if (videoTmp != null) videoTmp.delete();
        });

        if (isVideo) {
            final String filename = photo.filename;
            PhotoStore.IO.execute(() -> {
                boolean ok = videoTmp != null && PhotoStore.decryptToFile(c.getApplicationContext(), filename, videoTmp);
                PhotoStore.MAIN.post(() -> {
                    if (isFinishingHost()) return;
                    imageWrap.removeAllViews();
                    if (!ok || videoTmp == null || !videoTmp.exists()) {
                        TextView err = Ui.textCenter(c, "No se pudo abrir este video.", 11f, 0xFFFFFFFF);
                        imageWrap.addView(err, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
                        return;
                    }
                    try {
                        VideoView vv = new VideoView(c);
                        MediaController mc = new MediaController(c);
                        mc.setAnchorView(vv);
                        vv.setMediaController(mc);
                        imageWrap.addView(vv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT));
                        vv.setOnPreparedListener(mp -> {
                            try { mp.setVideoScalingMode(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT); } catch (Exception ignored) {}
                            if (dialog.isShowing()) {
                                vv.start();
                                mc.show();
                            }
                        });
                        vv.setOnErrorListener((mp, what, extra) -> {
                            imageWrap.removeAllViews();
                            TextView err = Ui.textCenter(c, "No se pudo reproducir este video en este teléfono.", 10f, 0xFFFFFFFF);
                            imageWrap.addView(err, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                                    ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
                            return true;
                        });
                        vv.setVideoPath(videoTmp.getAbsolutePath());
                        vv.start();
                    } catch (Throwable t) {
                        TextView err = Ui.textCenter(c, "No se pudo reproducir este video en este teléfono.", 10f, 0xFFFFFFFF);
                        imageWrap.addView(err, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
                    }
                });
            });
        }

        deleteBtn.setOnClickListener(v -> {
            host.vibrate(12);
            confirmDelete(photo, dialog);
        });

        dialog.show();
    }

    private boolean isFinishingHost() {
        return host.isFinishing() || host.isDestroyed();
    }

    private void confirmDelete(Photo photo, Dialog viewer) {
        final boolean isVideo = photo.isVideo();
        GlassView card = Ui.sheetCard(c);
        card.setRadius(28);
        LinearLayout col = Ui.column(c);
        TextView title = Ui.text(c, isVideo ? "¿Eliminar este video?" : "¿Eliminar esta foto?", 18f, Ui.INK);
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
                    if (isFinishingHost()) return;
                    host.vibrate(16);
                    host.toast(isVideo ? "Video eliminado" : "Foto eliminada");
                    refresh();
                });
            });
        });
        dlg.show();
    }

    // ------------------------------------------------------------------
    // Importar fotos y videos desde el teléfono
    // ------------------------------------------------------------------

    public void importFromUris(List<Uri> uris) {
        if (importing) {
            host.toast("Espera a que termine la importación");
            return;
        }
        if (uris == null || uris.isEmpty()) return;
        importing = true;
        final List<Uri> list = new ArrayList<>(uris);

        GlassView card = Ui.sheetCard(c);
        card.setRadius(28);
        LinearLayout col = Ui.column(c);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.addView(new GlyphView(c, "gallery", 34, Ui.INK), Ui.lp(Ui.dp(c, 34), Ui.dp(c, 34)));
        col.addView(Ui.space(c, 12));
        TextView status = Ui.textCenter(c, "Importando 1 de " + list.size() + "…", 14f, Ui.INK);
        TextView detail = Ui.textCenter(c, "Copiando a tu carpeta privada", 11f, Ui.INK_SOFT);
        col.addView(status);
        col.addView(Ui.space(c, 5));
        col.addView(detail);
        card.addView(col, Ui.lpMatchWrap());
        final Dialog progress = Ui.sheet(host, card, true);
        progress.setCancelable(false);
        progress.setCanceledOnTouchOutside(false);
        progress.show();

        final Context app = c.getApplicationContext();
        PhotoStore.IO.execute(() -> {
            int ok = 0, failed = 0;
            String lastError = null;
            List<Uri> done = new ArrayList<>();
            for (int i = 0; i < list.size(); i++) {
                final Uri uri = list.get(i);
                final int idx = i;
                PhotoStore.MAIN.post(() -> {
                    if (!isFinishingHost()) status.setText("Importando " + (idx + 1) + " de " + list.size() + "…");
                });
                PhotoStore.SaveResult r = importOne(app, uri);
                if (r != null && r.ok()) {
                    ok++;
                    done.add(uri);
                } else {
                    failed++;
                    lastError = r == null ? null : r.error;
                }
            }
            final int okCount = ok, failCount = failed;
            final String err = lastError;
            PhotoStore.MAIN.post(() -> {
                importing = false;
                try { progress.dismiss(); } catch (Exception ignored) {}
                if (isFinishingHost()) return;
                host.vibrate(okCount > 0 ? 16 : 30);
                refresh();
                if (okCount == 0) {
                    host.toast("No se pudo importar" + (failCount == 1 ? " el archivo" : " ninguno")
                            + (err == null ? "" : ": " + err));
                    return;
                }
                String msg = "Importados " + okCount + (okCount == 1 ? " archivo" : " archivos")
                        + (failCount > 0 ? " · " + failCount + " no se pudo" + (failCount == 1 ? "" : "n") : "");
                host.toast(msg);
                offerDeleteOriginals(done);
            });
        });
    }

    private PhotoStore.SaveResult importOne(Context app, Uri uri) {
        String mime = null;
        try { mime = app.getContentResolver().getType(uri); } catch (Exception ignored) {}
        boolean isVideo = mime != null && mime.toLowerCase(Locale.US).startsWith("video");
        if (mime == null) {
            String u = uri.toString().toLowerCase(Locale.US);
            isVideo = u.endsWith(".mp4") || u.endsWith(".3gp") || u.endsWith(".mkv") || u.endsWith(".webm")
                    || u.endsWith(".mov") || u.endsWith(".m4v") || u.endsWith(".avi");
        }
        File tmp = null;
        try {
            tmp = File.createTempFile(isVideo ? "imp_v_" : "imp_i_", isVideo ? ".mp4" : ".img", app.getCacheDir());
            try (InputStream in = app.getContentResolver().openInputStream(uri)) {
                if (in == null) return PhotoStore.SaveResult.fail("no se pudo abrir el archivo");
                try (FileOutputStream out = new FileOutputStream(tmp)) {
                    byte[] buf = new byte[64 * 1024];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                }
            }
            if (tmp.length() < 64) return PhotoStore.SaveResult.fail("el archivo está vacío");
            if (isVideo) {
                long dur = PhotoStore.videoDurationMs(tmp);
                return PhotoStore.saveVideoFile(app, tmp, dur, "video");
            }
            PhotoStore.SaveResult r = PhotoStore.importImageFile(app, tmp);
            if (r == null || !r.ok()) {
                // Algunos archivos sin tipo detectable pueden ser videos (p. ej. .mp4 sin MIME)
                long dur = PhotoStore.videoDurationMs(tmp);
                if (dur > 0) return PhotoStore.saveVideoFile(app, tmp, dur, "video");
            }
            return r;
        } catch (Throwable t) {
            android.util.Log.e("PhotosScreen", "No se pudo importar " + uri, t);
            return PhotoStore.SaveResult.fail("no se pudo leer el archivo");
        } finally {
            if (tmp != null) tmp.delete();
        }
    }

    private void offerDeleteOriginals(List<Uri> done) {
        GlassView card = Ui.sheetCard(c);
        card.setRadius(28);
        LinearLayout col = Ui.column(c);
        col.addView(Ui.text(c, "¿Borrar los originales?", 18f, Ui.INK));
        col.addView(Ui.space(c, 8));
        TextView desc = Ui.text(c, "Ya están guardados dentro de la app. Si los borras de la galería de tu teléfono, solo quedarán aquí como material de trabajo.", 11.5f, Ui.INK_SOFT);
        desc.setLineSpacing(0, 1.12f);
        col.addView(desc);
        col.addView(Ui.space(c, 16));
        LinearLayout row = Ui.row(c);
        TextView keep = Ui.lightButton(c, "Dejarlos", v -> {});
        row.addView(keep);
        row.addView(new Space(c), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView del = Ui.darkButton(c, "Borrar originales", v -> {});
        row.addView(del);
        col.addView(row, Ui.lpMatchWrap());
        card.addView(col, Ui.lpMatchWrap());
        final Dialog dlg = Ui.sheet(host, card, true);
        keep.setOnClickListener(v -> dlg.dismiss());
        del.setOnClickListener(v -> {
            dlg.dismiss();
            host.deleteOriginals(done);
        });
        dlg.show();
    }
}
