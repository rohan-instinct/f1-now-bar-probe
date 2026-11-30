package dev.instinct.f1nowbar.probe;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;

import java.util.EnumMap;
import java.util.Map;

/**
 * State-coloured Now Bar large icon, rasterized from the same adaptive-icon resources the launcher
 * aliases use. If rasterizing fails, the same resource is passed as a resource Icon. Cached per state.
 */
public final class IconFactory {
    private IconFactory() {}

    static final int SIZE = 192;
    private static final Map<FlagState, Icon> CACHE = new EnumMap<>(FlagState.class);

    public static synchronized Icon badge(Context ctx, FlagState s) {
        if (s == null) s = FlagState.GREEN;
        Icon i = CACHE.get(s);
        if (i == null) {
            Bitmap bm = fromResources(ctx, s);
            i = bm != null ? Icon.createWithBitmap(bm) : Icon.createWithResource(ctx, mipmapFor(s));
            CACHE.put(s, i);
        }
        return i;
    }

    static int mipmapFor(FlagState s) {
        switch (s) {
            case YELLOW: return R.mipmap.ic_launcher_yellow;
            case VSC: return R.mipmap.ic_launcher_vsc;
            case SC: return R.mipmap.ic_launcher_sc;
            case RED: return R.mipmap.ic_launcher_red;
            case CHEQUERED: return R.mipmap.ic_launcher_chequered;
            default: return R.mipmap.ic_launcher_green;
        }
    }

    /**
     * Rasterizes the same state adaptive-icon resource the launcher alias uses, so the badge and the
     * launcher icon come from one set of assets. Returns null on any failure; the caller then uses the same resource as an Icon. Unverified on a device.
     */
    static Bitmap fromResources(Context ctx, FlagState s) {
        try {
            Drawable d = ctx.getResources().getDrawable(mipmapFor(s), ctx.getTheme());
            if (d == null) return null;
            Bitmap b = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            d.setBounds(0, 0, SIZE, SIZE);
            d.draw(c);
            return b;
        } catch (Throwable t) {
            return null;
        }
    }
}
