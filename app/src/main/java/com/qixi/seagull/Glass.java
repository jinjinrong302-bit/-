package com.qixi.seagull;

import android.content.Context;
import android.view.View;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

import dalvik.system.DexClassLoader;

/**
 * 开源「LiquidGlass」液态玻璃控件（编译好的 dex，放在 assets/LiquidGlass.dex）的加载器。
 * 运行时才加载：加载失败就返回 null，调用方继续用自绘控件，应用不会因此闪退。
 */
public final class Glass {

    private static final String PKG = "com.liquidglass.java.miba.";
    private static ClassLoader loader;
    private static boolean tried = false;

    private Glass() {
    }

    /** 加载 assets 里的 dex。成功返回 true */
    public static synchronized boolean init(Context c) {
        if (tried) return loader != null;
        tried = true;
        try {
            File dir = c.getCodeCacheDir();
            File dex = new File(dir, "liquidglass.dex");
            if (dex.exists()) {
                dex.setWritable(true);
                dex.delete();
            }
            try (InputStream in = c.getAssets().open("LiquidGlass.dex");
                 FileOutputStream out = new FileOutputStream(dex)) {
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            }
            dex.setReadOnly();                       // 新版安卓要求动态加载的 dex 必须是只读
            File opt = new File(dir, "lg_opt");
            opt.mkdirs();
            ClassLoader cl = new DexClassLoader(dex.getAbsolutePath(), opt.getAbsolutePath(), null, c.getClassLoader());
            Class.forName(PKG + "LiquidButton", true, cl);   // 试加载一次，确认可用
            loader = cl;
        } catch (Throwable t) {
            loader = null;
        }
        return loader != null;
    }

    public static boolean ok() {
        return loader != null;
    }

    /** 创建控件：LiquidBottomTabs / LiquidButton / LiquidToggle / LiquidSlider */
    public static View create(Context c, String simpleName) {
        if (loader == null) return null;
        try {
            return (View) Class.forName(PKG + simpleName, true, loader).getConstructor(Context.class).newInstance(c);
        } catch (Throwable t) {
            return null;
        }
    }

    /** 按名字和参数调用方法（自动匹配 int/float/boolean 等基础类型），失败返回 null，不抛异常 */
    public static Object call(Object o, String name, Object... args) {
        if (o == null) return null;
        try {
            for (Method m : o.getClass().getMethods()) {
                if (!m.getName().equals(name) || m.getParameterTypes().length != args.length) continue;
                if (!matches(m.getParameterTypes(), args)) continue;
                return m.invoke(o, args);
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static boolean matches(Class<?>[] ps, Object[] args) {
        for (int i = 0; i < ps.length; i++) {
            Class<?> p = ps[i];
            Object a = args[i];
            if (p.isPrimitive()) {
                if (a == null) return false;
                if (p == int.class && !(a instanceof Integer)) return false;
                if (p == float.class && !(a instanceof Float)) return false;
                if (p == boolean.class && !(a instanceof Boolean)) return false;
                if (p == long.class && !(a instanceof Long)) return false;
                if (p == double.class && !(a instanceof Double)) return false;
            } else if (a != null && !p.isInstance(a)) {
                return false;
            }
        }
        return true;
    }

    /** 给控件设置监听：iface 是库里的接口名，handler 收到 (方法名, 参数) */
    public interface Handler {
        void on(String method, Object[] args);
    }

    public static Object listener(String ifaceSimpleName, final Handler h) {
        if (loader == null) return null;
        try {
            Class<?> iface = Class.forName(PKG + ifaceSimpleName, true, loader);
            return Proxy.newProxyInstance(loader, new Class[]{iface}, (InvocationHandler) (proxy, m, args) -> {
                String n = m.getName();
                if (n.equals("hashCode")) return System.identityHashCode(proxy);
                if (n.equals("equals")) return proxy == args[0];
                if (n.equals("toString")) return "GlassListener";
                try {
                    h.on(n, args == null ? new Object[0] : args);
                } catch (Throwable ignored) {
                }
                return null;
            });
        } catch (Throwable t) {
            return null;
        }
    }
}
