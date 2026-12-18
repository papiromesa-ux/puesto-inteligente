package com.puestointeligente.app;

import com.puestointeligente.app.Models.Category;
import com.puestointeligente.app.Models.Order;
import com.puestointeligente.app.Models.OrderItem;
import com.puestointeligente.app.Models.Product;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Cerebro local de Puesto Inteligente: entiende pedidos, consultas, ventas, historial y ayuda
 * sin internet. Si no reconoce algo, devuelve handled=false para que el asistente use la IA en línea.
 */
public class LocalBrain {
    public interface Host {
        void onBrainChanged();
        void onBrainNavigate(String screen);
    }

    public static class Reply {
        public boolean handled;
        public String text = "";
        public boolean changed = false;
        public String navigate = null;

        public static Reply handled(String text) {
            Reply r = new Reply();
            r.handled = true;
            r.text = text;
            return r;
        }

        public static Reply cloud() {
            Reply r = new Reply();
            r.handled = false;
            return r;
        }
    }

    private final Store store;
    private final Prefs prefs;
    private final Host host;
    private long lastProductId = 0;

    private static final Set<String> FILLERS = new HashSet<>(Arrays.asList(
            "bandeja", "bolsa", "caja", "unidad", "de", "del", "al", "a", "la", "el", "los", "las",
            "un", "una", "unos", "unas", "por", "favor", "mas", "otra", "vez", "gracias", "producto", "productos"));

    private static final Set<String> ALIAS_WORDS = new HashSet<>(Arrays.asList(
            "esto", "eso", "este", "ese", "esta", "esa", "mismo", "misma", "mismos", "mismas", "mismo"));

    private static final Set<String> LEADING_STOP = new HashSet<>(Arrays.asList(
            "por", "favor", "quiero", "necesito", "damelo", "damela", "damelos", "damelas", "dame",
            "poneme", "ponme", "pon", "agregame", "agrega", "agregale", "anademe", "anade", "sumame",
            "suma", "sumale", "meteme", "mete", "cargame", "carga", "registrame", "registra", "apuntame",
            "apunta", "anotame", "anota", "al", "pedido", "en", "el", "la", "de", "a", "tambien",
            "quitame", "quita", "restame", "resta", "sacame", "saca", "eliminame", "elimina", "borrame",
            "borra", "descontame", "descuenta", "deja", "dejame"));

    private static final Map<String, Integer> NUM_WORDS = new HashMap<>();
    static {
        String[][] pairs = {
                {"cero", "0"}, {"un", "1"}, {"uno", "1"}, {"una", "1"}, {"dos", "2"}, {"tres", "3"},
                {"cuatro", "4"}, {"cinco", "5"}, {"seis", "6"}, {"siete", "7"}, {"ocho", "8"},
                {"nueve", "9"}, {"diez", "10"}, {"once", "11"}, {"doce", "12"}, {"trece", "13"},
                {"catorce", "14"}, {"quince", "15"}, {"dieciseis", "16"}, {"diecisiete", "17"},
                {"dieciocho", "18"}, {"diecinueve", "19"}, {"veinte", "20"}, {"veintiun", "21"},
                {"veintiuno", "21"}, {"veintiuna", "21"}, {"veintidos", "22"}, {"veintitres", "23"},
                {"veinticuatro", "24"}, {"veinticinco", "25"}, {"veintiseis", "26"}, {"veintisiete", "27"},
                {"veintiocho", "28"}, {"veintinueve", "29"}, {"treinta", "30"}, {"cuarenta", "40"},
                {"cincuenta", "50"}, {"sesenta", "60"}, {"setenta", "70"}, {"ochenta", "80"},
                {"noventa", "90"}, {"cien", "100"}, {"ciento", "100"}, {"doscientos", "200"},
                {"trescientos", "300"}, {"cuatrocientos", "400"}, {"quinientos", "500"},
                {"seiscientos", "600"}, {"setecientos", "700"}, {"ochocientos", "800"},
                {"novecientos", "900"}, {"mil", "1000"}
        };
        for (String[] p : pairs) NUM_WORDS.put(p[0], Integer.parseInt(p[1]));
    }

    public LocalBrain(Host host) {
        this.host = host;
        this.store = Store.get();
        this.prefs = Prefs.get();
    }

    // ------------------------------------------------------------------
    // Utilidades de texto
    // ------------------------------------------------------------------

    public static String norm(String s) {
        if (s == null) return "";
        String n = Normalizer.normalize(s.toLowerCase(Locale.ROOT), Normalizer.Form.NFD);
        n = n.replaceAll("\\p{M}+", "");
        return n;
    }

    private static String cleanNorm(String s) {
        return norm(s).replaceAll("[^a-z0-9\\s]", " ").replaceAll("\\s+", " ").trim();
    }

    private static String normalizeToken(String t) {
        if (t == null) return "";
        String x = norm(t).replaceAll("[^a-z0-9]", "");
        if (x.isEmpty()) return "";
        Integer num = NUM_WORDS.get(x);
        if (num != null) return String.valueOf(num);
        if (x.length() > 3 && x.endsWith("s") && !x.endsWith("ss")) x = x.substring(0, x.length() - 1);
        return x;
    }

    private static List<String> meaningfulTokens(String phrase) {
        List<String> out = new ArrayList<>();
        String n = cleanNorm(phrase);
        if (n.isEmpty()) return out;
        for (String raw : n.split(" ")) {
            String t = normalizeToken(raw);
            if (t.isEmpty() || FILLERS.contains(t)) continue;
            if (!out.contains(t)) out.add(t);
        }
        return out;
    }

    private static String collapseNumberPhrases(String n) {
        // "treinta y dos" -> "32", "cuarenta y cinco" -> "45"...
        Pattern p = Pattern.compile("\\b(treinta|cuarenta|cincuenta|sesenta|setenta|ochenta|noventa)\\s+y\\s+(uno|un|dos|tres|cuatro|cinco|seis|siete|ocho|nueve)\\b");
        Matcher m = p.matcher(n);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            int tens = NUM_WORDS.getOrDefault(m.group(1), 0);
            int units = NUM_WORDS.getOrDefault(m.group(2), 0);
            m.appendReplacement(sb, String.valueOf(tens + units));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    // ------------------------------------------------------------------
    // Coincidencia de productos
    // ------------------------------------------------------------------

    private static class Match {
        Product product;
        List<Product> options = new ArrayList<>();
    }

    private Match matchProduct(String phrase) {
        Match res = new Match();
        List<String> qt = meaningfulTokens(phrase);
        if (qt.isEmpty()) return res;
        List<Product> all = store.allActiveProducts();
        List<Product> sorted = new ArrayList<>(all);
        final Map<Long, Double> scores = new HashMap<>();
        for (Product p : all) {
            List<String> pt = meaningfulTokens(p.name);
            if (pt.isEmpty()) continue;
            int matched = 0;
            for (String q : qt) {
                boolean found = false;
                for (String w : pt) {
                    if (w.equals(q) || (q.length() >= 4 && w.length() >= 4 && (w.startsWith(q) || q.startsWith(w)))) {
                        found = true;
                        break;
                    }
                }
                if (found) matched++;
            }
            if (matched == qt.size()) {
                double f1 = 2.0 * matched / (qt.size() + pt.size());
                if (matched == pt.size() && qt.size() == pt.size()) f1 += 0.01;
                scores.put(p.id, f1);
            } else {
                scores.put(p.id, 0.0);
            }
        }
        sorted.sort((a, b) -> Double.compare(scores.get(b.id), scores.get(a.id)));
        double top = scores.get(sorted.get(0).id);
        if (top < 0.45) return res;
        double second = sorted.size() > 1 ? scores.get(sorted.get(1).id) : 0;
        if (second > 0 && top - second < 0.06) {
            for (Product p : sorted) {
                double sc = scores.get(p.id);
                if (sc > 0 && top - sc < 0.06 && res.options.size() < 5) res.options.add(p);
            }
            return res;
        }
        res.product = sorted.get(0);
        return res;
    }

    private String optionsText(List<Product> opts) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < opts.size(); i++) {
            if (i > 0) sb.append(i == opts.size() - 1 ? " o " : ", ");
            sb.append(opts.get(i).name.replaceFirst("(?i)^(bandeja|bolsa)\\s+de\\s+", ""));
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------
    // Entrada principal
    // ------------------------------------------------------------------

    public Reply handle(String userText) {
        if (userText == null || userText.trim().isEmpty()) {
            return Reply.handled("Escríbeme o dímelo por voz: por ejemplo «3 manzanas verdes y 2 fresas».");
        }
        String raw = userText.trim();
        String n = cleanNorm(raw);
        n = collapseNumberPhrases(n);
        Reply r;

        // 1) Atajos de navegación
        r = tryNavigation(n);
        if (r != null) return r;

        // 2) Ayuda / cómo hacer
        r = tryHelp(n);
        if (r != null) return r;

        // 3) Nuevo pedido / cliente / vaciar / guardar / cobrar
        r = tryOrderCommands(raw, n);
        if (r != null) return r;

        // 4) Consultas: ventas, deudas, clientes, total actual, precios, catálogo
        r = tryQueries(raw, n);
        if (r != null) return r;

        // 5) Agregar o quitar productos
        r = tryAddRemove(raw, n);
        if (r != null) return r;

        return Reply.cloud();
    }

    // ------------------------------------------------------------------
    // Navegación
    // ------------------------------------------------------------------

    private Reply tryNavigation(String n) {
        boolean go = n.startsWith("abre ") || n.startsWith("abrir ") || n.startsWith("ve a ") || n.startsWith("ir a ")
                || n.startsWith("muestrame ") || n.startsWith("mostrar ") || n.startsWith("llévame a ") || n.startsWith("llevame a ")
                || n.startsWith("anda a ");
        if (!go) return null;
        String dest;
        if (n.contains("foto") || n.contains("camara") || n.contains("video")) dest = "photos";
        else if (n.contains("calculadora") || n.contains("calcular") || n.contains("cuentas rapidas")) dest = "calculator";
        else if (n.contains("catalogo") || n.contains("editar producto") || n.contains("productos")) dest = "catalog";
        else if (n.contains("historial") || n.contains("pedido")) dest = "orders";
        else if (n.contains("ajuste") || n.contains("configur")) dest = "settings";
        else if (n.contains("asistente") || n.contains("ia") || n.contains("chat")) dest = "assistant";
        else if (n.contains("inicio") || n.contains("vender") || n.contains("caja") || n.contains("puesto")) dest = "home";
        else return null;
        Reply r = Reply.handled("Abriendo " + (dest.equals("photos") ? "Fotos privadas" : dest.equals("calculator") ? "Calculadora"
                : dest.equals("catalog") ? "Catálogo"
                : dest.equals("orders") ? "Historial de pedidos" : dest.equals("settings") ? "Ajustes"
                : dest.equals("assistant") ? "Asistente" : "Pedido") + "…");
        r.navigate = dest;
        return r;
    }

    // ------------------------------------------------------------------
    // Ayuda
    // ------------------------------------------------------------------

    private Reply tryHelp(String n) {
        boolean how = n.contains("como ") || n.contains("ayuda") || n.contains("que puedes hacer")
                || n.contains("que sabes hacer") || n.contains("comandos") || n.contains("como funciona")
                || n.contains("para que sirve") || n.contains("instrucciones");
        boolean saysApp = n.contains("app") || n.contains("aplicacion") || n.contains("puesto") || n.contains("programa");
        if (!how && !n.contains("ayuda")) return null;

        if (n.contains("precio")) {
            return Reply.handled("Para cambiar un precio: Ajustes → Catálogo → toca ✎ en el producto → escribe el nuevo precio → Guardar. " +
                    "El pedido en curso usa el precio nuevo al instante; los pedidos viejos conservan su precio original.");
        }
        if (n.contains("agregar producto") || n.contains("anadir producto") || n.contains("nuevo producto") || n.contains("crear producto")
                || n.matches(".*\\b(agrego|agregar|anado|anadir|creo|crear|meto|meter)\\s+(un\\s+)?producto\\b.*")) {
            return Reply.handled("Para agregar un producto: Ajustes → Catálogo → botón «+ Producto». Ponle nombre, precio, unidad (Bandeja, Bolsa…), categoría e icono. " +
                    "También puedes crear categorías nuevas.");
        }
        if (n.contains("borrar producto") || n.contains("eliminar producto") || n.contains("quitar producto")) {
            return Reply.handled("Para borrar un producto: Ajustes → Catálogo → toca el basurero 🗑 en el producto. " +
                    "No se borra de los pedidos ya guardados: el historial queda intacto.");
        }
        if (n.contains("ordenar") || n.contains("orden") || n.contains("mover producto") || n.contains("cambiar de lugar")) {
            return Reply.handled("Para cambiar el orden: Ajustes → Catálogo. Usa las flechas ↑ ↓ de cada producto para moverlo dentro de su categoría. " +
                    "Toca «Categorías» para renombrar, reordenar, agregar o borrar secciones.");
        }
        if (n.contains("categoria")) {
            return Reply.handled("En Ajustes → Catálogo toca «Categorías»: puedes agregar, renombrar, reordenar (↑ ↓) y borrar categorías vacías.");
        }
        if (n.contains("foto") || n.contains("camara") || n.contains("video") || n.contains("importar") || n.contains("galeria")) {
            return Reply.handled("Pestaña Fotos → «Abrir cámara»: toma fotos o cambia a «Video» abajo del obturador para grabar (hasta 5 minutos). " +
                    "Con «Importar» pasas fotos y videos de tu galería a la carpeta privada de la app y luego puedes borrar los originales. " +
                    "Todo queda guardado en privado dentro de la app, no aparece en tu galería y no se sube a ningún lado. " +
                    "Si tienes el candado activo, al entrar a Fotos te pide tu huella, rostro o el PIN/patrón de tu teléfono.");
        }
        if (n.contains("calculadora") || n.contains("multiplicar") || n.contains("dividir") || n.contains("sacar cuenta") || n.contains("sacar porcentaje")) {
            return Reply.handled("Abre la Calculadora con el botón verde «Calculadora» arriba del catálogo (o dime «abre la calculadora»). " +
                    "Es una calculadora normal: suma, resta, multiplica, divide, saca porcentajes con «%», borra con el botón de borrar y limpia todo con «AC».");
        }
        if (n.contains("candado") || n.contains("bloqueo") || n.contains("contrasena") || n.contains("clave") || n.contains("huella") || n.contains("rostro") || n.contains("face") || n.contains("pin")) {
            return Reply.handled("Para bloquear la app: Ajustes → Candado y privacidad → «Activar candado». Creas un PIN de respaldo de 4 a 8 números " +
                    "y recibes un código de recuperación. Para entrar usas la huella, el rostro o el PIN/patrón de tu teléfono, igual que en las apps de Google; " +
                    "el PIN de la app es el respaldo. Con el candado activo, entrar a Fotos también pide ese desbloqueo.");
        }
        if (n.contains("historial") || n.contains("buscar pedido") || n.contains("ver pedidos") || n.contains("pedidos guardados")) {
            return Reply.handled("Pestaña Pedidos: escribe el nombre del cliente en el buscador o filtra por Pendientes, Pagados u Hoy. " +
                    "Toca un pedido para ver todo lo que llevaba, editarlo, repetirlo, marcarlo pagado, compartir el recibo o eliminarlo.");
        }
        if (n.contains("cliente") || n.contains("nuevo pedido") || n.contains("nuevo carrito") || n.contains("empezar pedido")) {
            return Reply.handled("Toca «+ Nuevo pedido» arriba del catálogo, escribe el nombre del cliente (y una nota o caja si quieres) y empieza a tocar productos. " +
                    "También puedes decírmelo aquí: «nuevo pedido para Matilda».");
        }
        if (n.contains("restar") || n.contains("quitar") || n.contains("equivoc")) {
            return Reply.handled("Para restar: toca la cantidad verde del producto (−1), mantén presionado el producto, o usa los botones − dentro del pedido. " +
                    "También puedes decirme «quita 2 fresas».");
        }
        if (n.contains("cobrar") || n.contains("vuelto") || n.contains("efectivo")) {
            return Reply.handled("Toca «Cobrar» en la barra de abajo. Revisa el pedido, escribe el nombre del cliente, elige Efectivo, Transferencia o Tarjeta " +
                    "y si te dan efectivo anota lo recibido para calcular el vuelto. Puedes cobrar y guardar como pagado, o guardar como pendiente.");
        }
        if (n.contains("nombre") || n.contains("moneda") || n.contains("simbolo")) {
            return Reply.handled("Ajustes → Mi puesto: ahí cambias el nombre de la app y el símbolo de moneda (por ejemplo $, ₡, S/, Q, L, C$, €).");
        }
        if (n.contains("proveedor") || n.contains("propia ia") || n.contains("mi ia") || n.contains("clave api")
                || n.contains("api key") || n.contains("conectar la ia") || n.contains("configurar la ia") || n.contains("configurar ia")
                || n.contains("conectar mi ia")) {
            return Reply.handled("Para usar tu propia IA: Ajustes → IA y voz → Proveedor propio. Escribe la URL base (ejemplo: https://api.openai.com/v1), " +
                    "el modelo y la clave si tu proveedor la pide; toca «Guardar» y luego «Probar» para ver si conecta o el error exacto. " +
                    "Si lo dejas vacío, uso la IA gratuita.");
        }
        if (n.contains("voz") || n.contains("hablar") || n.contains("microfono") || n.contains("ia") || n.contains("asistente") || n.contains("inteligencia")) {
            return Reply.handled("Toca el micrófono 🎤 y habla. Entiendo cosas como «pon 3 manzanas verdes y 2 fresas», «quita 1 fresa», " +
                    "«nuevo pedido para Ana», «cuánto va el pedido», «cuánto vendí hoy» o «cómo cambio un precio». " +
                    "La IA local funciona sin internet; para preguntas generales uso la IA en línea gratuita si está activada. " +
                    "Si quieres usar tu propia IA, configúrala en Ajustes → IA y voz → Proveedor propio y toca «Probar».");
        }
        if (n.contains("respaldo") || n.contains("nube") || n.contains("datos") || n.contains("privacidad") || n.contains("seguro")) {
            return Reply.handled("Todo se guarda solo en este teléfono: pedidos, fotos y chat. No hay cuentas ni nube y no se comparte nada. " +
                    "Activa el candado en Ajustes → Candado y privacidad para que nadie más abra la app ni vea tus fotos.");
        }
        if (n.contains("idioma") || n.contains("voz de")) {
            return Reply.handled("La app está en español y la voz usa el reconocimiento de voz de tu teléfono en español.");
        }
        if (saysApp || n.contains("app") || how) {
            return Reply.handled("Soy tu asistente de Puesto Inteligente. Puedo:\n" +
                    "• Armar el pedido: «3 manzanas verdes y 2 fresas», «20 ciruelas», «quita 1 fresa».\n" +
                    "• Manejar el pedido: «nuevo pedido para Matilda», «cambiar cliente a Ana», «vaciar pedido».\n" +
                    "• Guardar y cobrar: «guardar pedido», «cobrar el pedido», «marcar pagado el pedido de Matilda».\n" +
                    "• Consultar: «cuánto va el pedido», «cuánto vendí hoy», «cuánto me deben», «qué llevaba Matilda», «cuánto cuesta la bandeja de fresa».\n" +
                    "• Enseñarte la app: «cómo cambio un precio», «cómo tomo una foto», «cómo activo el candado», «abre la calculadora», «cómo conecto mi propia IA».\n" +
                    "Y si tienes una duda general, pregúntame normal: uso IA gratuita en línea cuando hace falta.");
        }
        return null;
    }

    // ------------------------------------------------------------------
    // Comandos de pedido
    // ------------------------------------------------------------------

    private Reply tryOrderCommands(String raw, String n) {
        // Nuevo pedido
        boolean newOrder = Pattern.compile("\\b(nuevo|nueva|otro|otra|empezar|iniciar|crear|comenzar)\\s+(pedido|carrito|orden|venta|cuenta)\\b").matcher(n).find()
                || Pattern.compile("^(pedido|carrito|venta)\\s+para\\s+").matcher(n).find();
        if (newOrder && !n.contains("que ") && !n.contains("cuanto ") && !n.contains("como ") && !n.contains("cual ")) {
            String client = extractRawClient(raw);
            if (client == null || client.isEmpty()) {
                return Reply.handled("¿Para quién es el nuevo pedido? Dime, por ejemplo: «nuevo pedido para Matilda».");
            }
            Order old = store.getOrCreateDraft();
            if (!old.items.isEmpty()) {
                String c = old.client.trim().isEmpty() ? "Mostrador" : old.client.trim();
                store.saveOrder(old.id, c, old.note, "", "pendiente");
                Order created = store.createDraft();
                store.updateDraftInfo(created.id, client, "");
                prefs.setDraftOrderId(created.id);
                host.onBrainChanged();
                Reply r = Reply.handled("Guardé el pedido anterior de " + c + " como pendiente. Listo: nuevo pedido #" +
                        created.number() + " para " + client + ". Toca los productos o dime qué lleva.");
                r.changed = true;
                return r;
            } else {
                store.updateDraftInfo(old.id, client, "");
                prefs.setDraftOrderId(old.id);
                host.onBrainChanged();
                Reply r = Reply.handled("Listo: pedido #" + old.number() + " para " + client + ". Toca los productos o dime qué lleva, por ejemplo «3 manzanas verdes».");
                r.changed = true;
                return r;
            }
        }

        // Cambiar cliente del pedido actual
        if (n.matches("^(cambiar|poner|pon|el)\\s+cliente\\b.*") || n.startsWith("cliente ") || n.startsWith("el cliente es ")
                || n.startsWith("a nombre de ")) {
            String client = extractRawClientAfterCliente(raw);
            if (client == null || client.isEmpty()) {
                return Reply.handled("¿Cómo se llama el cliente? Dime: «cambiar cliente a Matilda».");
            }
            Order d = store.getOrCreateDraft();
            store.updateDraftInfo(d.id, client, d.note);
            host.onBrainChanged();
            Reply r = Reply.handled("Listo, el pedido #" + d.number() + " ahora está a nombre de " + client + ".");
            r.changed = true;
            return r;
        }

        // Vaciar / descartar pedido actual
        if (n.matches("^(vaciar|vacía|vacia|limpiar|limpia|borrar|borra|descartar|descarta|eliminar|elimina|anular|anula)\\s+(el\\s+|mi\\s+)?(pedido|carrito|cuenta|orden).*")
                && !n.contains(" de ")) {
            Order d = store.getOrCreateDraft();
            int count = d.itemCount();
            if (count == 0) return Reply.handled("El pedido actual ya está vacío.");
            store.clearItems(d.id);
            store.updateDraftInfo(d.id, "", "");
            host.onBrainChanged();
            Reply r = Reply.handled("Listo, vacié el pedido actual (" + count + " artículos). Empezamos de cero.");
            r.changed = true;
            return r;
        }

        // Guardar como pendiente
        boolean save = n.equals("guardar pedido") || n.equals("guarda el pedido") || n.equals("guarda pedido")
                || n.equals("guardar el pedido") || n.equals("dejar pendiente") || n.equals("dejalo pendiente")
                || n.equals("guardar como pendiente") || n.equals("guarda como pendiente") || n.equals("guardar pendiente")
                || n.equals("pendiente") || n.equals("guardalo pendiente");
        if (save) {
            Order d = store.getOrCreateDraft();
            if (d.items.isEmpty()) return Reply.handled("El pedido actual está vacío: agrega productos antes de guardarlo.");
            if (d.client.trim().isEmpty()) return Reply.handled("¿A nombre de quién guardo el pedido? Dime «cambiar cliente a …» y vuelve a pedirme guardarlo.");
            store.saveOrder(d.id, d.client, d.note, "", "pendiente");
            prefs.setDraftOrderId(0);
            host.onBrainChanged();
            Reply r = Reply.handled("Pedido #" + d.number() + " de " + d.client + " guardado como pendiente. Total: " + Ui.money(d.total) + ".");
            r.changed = true;
            return r;
        }

        // Cobrar / marcar pagado
        boolean charge = n.matches("^(cobrar|cobra|cobrate|pagar|paga|marcar como pagado|marcar pagado|marca como pagado|marca pagado)\\b.*")
                || n.startsWith("cobrar el pedido") || n.startsWith("cobra el pedido") || n.startsWith("cobrar pedido") || n.startsWith("cobra pedido");
        if (charge) {
            String client = extractChargeClient(n);
            if (client != null && !client.isEmpty()) {
                // buscar el pedido pendiente más reciente de ese cliente
                List<Order> all = store.listOrders("", "pending");
                List<Order> mine = new ArrayList<>();
                String cn = norm(client);
                for (Order o : all) if (norm(o.client).contains(cn)) mine.add(o);
                if (mine.isEmpty()) {
                    return Reply.handled("No encontré pedidos pendientes de " + client + ".");
                }
                Order o = mine.get(0); // ya vienen del más reciente al más viejo
                store.markPaid(o.id, "Efectivo");
                host.onBrainChanged();
                Reply r = Reply.handled("Pedido #" + o.number() + " de " + o.client + " marcado como pagado. Total: " + Ui.money(o.total) + ".");
                r.changed = true;
                return r;
            }
            Order d = store.getOrCreateDraft();
            if (d.items.isEmpty()) return Reply.handled("El pedido actual está vacío. Agrega productos antes de cobrar.");
            if (d.client.trim().isEmpty()) return Reply.handled("¿A nombre de quién cobro el pedido? Dime «cambiar cliente a …» y vuelve a decirme «cobrar el pedido».");
            store.saveOrder(d.id, d.client, d.note, "Efectivo", "pagado");
            prefs.setDraftOrderId(0);
            host.onBrainChanged();
            Reply r = Reply.handled("¡Cobrado! Pedido #" + d.number() + " de " + d.client + " por " + Ui.money(d.total) + ", guardado como pagado en Efectivo.");
            r.changed = true;
            return r;
        }
        return null;
    }

    private String extractChargeClient(String n) {
        Matcher m = Pattern.compile("^(?:cobrar|cobra|cobrate|pagar|paga|marcar como pagado|marcar pagado|marca como pagado|marca pagado)\\s+" +
                "(?:el\\s+|la\\s+)?(?:pedido|cuenta|orden|venta)\\s+de\\s+(.+)$").matcher(n);
        if (m.matches()) return m.group(1).trim();
        m = Pattern.compile("^(?:cobrar|cobra|cobrate|pagar|paga|marcar como pagado|marcar pagado|marca como pagado|marca pagado)\\s+" +
                "(?:el\\s+|la\\s+)?(?:pedido|cuenta|orden|venta)\\s+(?:a|para)\\s+(.+)$").matcher(n);
        if (m.matches()) return m.group(1).trim();
        m = Pattern.compile("^(?:cobrar|cobra|cobrate|pagar|paga)\\s+(?:a\\s+)?(.+)$").matcher(n);
        if (m.matches()) {
            String c = m.group(1).trim();
            if (!c.equals("el pedido") && !c.equals("pedido") && !c.equals("la cuenta") && !c.equals("cuenta")
                    && !c.equals("el pedido actual") && !c.equals("el actual") && !c.equals("ahora")) return c;
        }
        return null;
    }

    private String extractRawClient(String raw) {
        Matcher m = Pattern.compile("(?i)\\b(?:para|a nombre de)\\s+([\\p{L}0-9][\\p{L}0-9 .'-]{0,40})").matcher(raw);
        if (m.find()) {
            String s = m.group(1).trim().replaceAll("[.,;!?]+$", "");
            return s.isEmpty() ? null : s;
        }
        return null;
    }

    private String extractRawClientAfterCliente(String raw) {
        Matcher m = Pattern.compile("(?i)\\bcliente\\s+(?:a|para|es|sea|sera|será)?\\s*([\\p{L}0-9][\\p{L}0-9 .'-]{0,40})").matcher(raw);
        if (m.find()) {
            String s = m.group(1).trim().replaceAll("[.,;!?]+$", "");
            return s.isEmpty() ? null : s;
        }
        m = Pattern.compile("(?i)\\ba nombre de\\s+([\\p{L}0-9][\\p{L}0-9 .'-]{0,40})").matcher(raw);
        if (m.find()) return m.group(1).trim();
        return null;
    }

    // ------------------------------------------------------------------
    // Consultas
    // ------------------------------------------------------------------

    private Reply tryQueries(String raw, String n) {
        // Ventas
        if (n.contains("vendi") || n.contains("vendido") || n.contains("ventas") || n.contains("facture") || n.contains("recaude")) {
            if (n.contains("producto") || n.contains("mas se vende") || n.contains("mas vendido")) {
                return Reply.handled("Todavía no llevo ranking de productos más vendidos. Puedo decirte cuánto vendiste hoy, ayer, esta semana o este mes, y cuánto tienes por cobrar.");
            }
            Calendar cal = Calendar.getInstance();
            long now = System.currentTimeMillis();
            long start, end = now + 1000;
            String label;
            long today = Store.startOfToday();
            if (n.contains("ayer")) {
                start = today - 86400000L; end = today; label = "ayer";
            } else if (n.contains("semana")) {
                cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0);
                int dow = cal.get(Calendar.DAY_OF_WEEK); // domingo=1
                int back = (dow == Calendar.SUNDAY) ? 6 : dow - Calendar.MONDAY;
                cal.add(Calendar.DAY_OF_YEAR, -back);
                start = cal.getTimeInMillis(); label = "esta semana";
            } else if (n.contains("mes")) {
                cal.set(Calendar.DAY_OF_MONTH, 1); cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0);
                cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0);
                start = cal.getTimeInMillis(); label = "este mes";
            } else {
                start = today; label = "hoy";
            }
            double total = store.paidTotalBetween(start, end);
            int count = store.paidCountBetween(start, end);
            double pending = store.pendingTotal();
            int pcount = store.pendingCount();
            String txt = "Vendiste " + Ui.money(total) + " " + label + " en " + count + (count == 1 ? " pedido pagado." : " pedidos pagados.");
            if (pending > 0.0001) txt += " Tienes " + Ui.money(pending) + " por cobrar en " + pcount + (pcount == 1 ? " pedido pendiente." : " pedidos pendientes.");
            return Reply.handled(txt);
        }

        // Pendientes / deudas generales
        if (n.contains("me deben") || n.contains("por cobrar") || n.contains("pendientes") || n.contains("quien me debe")
                || n.contains("cuanto hay pendiente") || n.contains("cuanto esta pendiente")) {
            List<Order> pending = store.listOrders("", "pending");
            if (pending.isEmpty()) return Reply.handled("No tienes pedidos pendientes. Todo está cobrado. ✔");
            StringBuilder sb = new StringBuilder();
            sb.append("Te deben ").append(Ui.money(store.pendingTotal())).append(" en ").append(pending.size())
                    .append(pending.size() == 1 ? " pedido pendiente" : " pedidos pendientes");
            if (n.contains("quien")) {
                sb.append(":\n");
                Map<String, Double> byClient = new HashMap<>();
                for (Order o : pending) {
                    String c = o.client.trim().isEmpty() ? "Sin nombre" : o.client.trim();
                    byClient.put(c, byClient.getOrDefault(c, 0.0) + o.total);
                }
                int k = 0;
                for (Map.Entry<String, Double> e : byClient.entrySet()) {
                    if (k++ >= 6) { sb.append("…\n"); break; }
                    sb.append("• ").append(e.getKey()).append(": ").append(Ui.money(e.getValue())).append("\n");
                }
            } else {
                sb.append(": ");
                int k = 0;
                for (Order o : pending) {
                    if (k++ >= 4) { sb.append("…"); break; }
                    if (k > 1) sb.append(", ");
                    sb.append(o.client.trim().isEmpty() ? "Sin nombre" : o.client.trim()).append(" #").append(o.number())
                            .append(" (").append(Ui.money(o.total)).append(")");
                }
                sb.append(".");
            }
            return Reply.handled(sb.toString().trim());
        }

        // Total del pedido actual
        boolean currentTotal = n.matches("^(cuanto\\s+)?(va|es|lleva|tengo|total|llevamos)(\\s+el\\s+pedido|\\s+la\\s+cuenta|\\s+el\\s+total|\\s+total|\\s+actual|\\s+ahora)?$")
                || n.equals("total") || n.equals("total del pedido") || n.equals("cuanto es") || n.equals("cuanto va")
                || n.equals("cuanto va el pedido") || n.equals("cuanto lleva el pedido") || n.equals("cuanto es el total")
                || n.equals("cuanto debo cobrar") || n.equals("cuanto tengo") || n.equals("cuanto tengo que cobrar")
                || n.equals("cuanto es la cuenta") || n.equals("cuanto va la cuenta") || n.equals("cuanto llevo");
        if (currentTotal) {
            Order d = store.getOrCreateDraft();
            if (d.items.isEmpty()) return Reply.handled("El pedido actual está vacío. Toca productos o dime qué lleva el cliente.");
            String who = d.client.trim().isEmpty() ? "El pedido actual" : "El pedido de " + d.client;
            StringBuilder sb = new StringBuilder(who + " lleva " + d.itemCount() + " artículos y va en " + Ui.money(d.total) + ":\n");
            int k = 0;
            for (OrderItem it : d.items) {
                if (k++ >= 6) { sb.append("…"); break; }
                sb.append("• ").append(it.qty).append("× ").append(it.name).append(" — ").append(Ui.money(it.subtotal())).append("\n");
            }
            return Reply.handled(sb.toString().trim());
        }

        // Qué lleva el pedido actual
        if (n.equals("que lleva el pedido") || n.equals("que lleva mi pedido") || n.equals("que tengo en el pedido")
                || n.equals("que hay en el pedido") || n.equals("que lleva la cuenta") || n.equals("que lleva")
                || n.equals("que tengo") || n.equals("detalle del pedido") || n.equals("ver pedido")) {
            Order d = store.getOrCreateDraft();
            if (d.items.isEmpty()) return Reply.handled("El pedido actual está vacío.");
            StringBuilder sb = new StringBuilder((d.client.trim().isEmpty() ? "El pedido" : "El pedido de " + d.client) + " lleva:\n");
            for (OrderItem it : d.items) {
                sb.append("• ").append(it.qty).append("× ").append(it.name).append(" — ").append(Ui.money(it.subtotal())).append("\n");
            }
            sb.append("Total: ").append(Ui.money(d.total));
            return Reply.handled(sb.toString());
        }

        // Precio de un producto
        Matcher pm = Pattern.compile("^(?:cuanto\\s+)?(?:cuesta|cuestan|vale|valen|sale|salen|esta|estan|precio\\s+de)\\s+(.+)$").matcher(n);
        if (pm.matches()) {
            String phrase = pm.group(1);
            Match m = matchProduct(phrase);
            if (m.product != null) {
                Product p = m.product;
                return Reply.handled(p.name + " cuesta " + Ui.money(p.price) + " por " + p.unit.toLowerCase() + ".");
            }
            if (!m.options.isEmpty()) {
                StringBuilder sb = new StringBuilder("Hay varias opciones: ");
                for (int i = 0; i < m.options.size(); i++) {
                    if (i > 0) sb.append("; ");
                    Product p = m.options.get(i);
                    sb.append(p.name).append(" (").append(Ui.money(p.price)).append(")");
                }
                return Reply.handled(sb.append(". ¿Cuál te interesa?").toString());
            }
            return Reply.handled("No encontré «" + phrase + "» en el catálogo. Revisa el nombre en Ajustes → Catálogo.");
        }

        // Catálogo / qué productos hay
        if (n.contains("que productos") || n.contains("que tienes") || n.contains("que vendes") || n.contains("lista de productos")
                || n.contains("muestrame los productos") || n.equals("catalogo") || n.contains("cuales productos")) {
            String after = n.replaceFirst("^.*?(de|sobre|tienes|vendes|hay)\\s+", "").trim();
            List<Category> cats = store.categories();
            List<Product> all = store.allActiveProducts();
            String afterClean = cleanNorm(after);
            boolean generic = after.isEmpty() || afterClean.equals(n) || afterClean.equals("productos") || afterClean.equals("de")
                    || afterClean.equals("en el catalogo") || afterClean.equals("que productos hay") || afterClean.equals("que productos tienes")
                    || afterClean.equals("que vendes") || afterClean.equals("lista de productos") || afterClean.equals("muestrame los productos")
                    || afterClean.equals("muestrame el catalogo") || afterClean.equals("productos hay")
                    || n.matches("^(que\\s+productos(\\s+hay|\\s+tienes)?|que\\s+vendes|catalogo|lista\\s+de\\s+productos|muestrame\\s+(los\\s+)?productos|cuales\\s+son\\s+los\\s+productos)$");
            if (generic) {
                StringBuilder sb = new StringBuilder("Tienes " + all.size() + " productos en " + cats.size() + " categorías: ");
                for (int i = 0; i < cats.size(); i++) {
                    if (i > 0) sb.append(", ");
                    sb.append(cats.get(i).name).append(" (").append(store.categoryProductCount(cats.get(i).id)).append(")");
                }
                return Reply.handled(sb.append(". Dime «qué productos hay de uvas» para ver una sección.").toString());
            }
            String q = afterClean;
            if (q.startsWith("de ")) q = q.substring(3).trim();
            if (q.startsWith("productos ")) q = q.substring("productos ".length()).trim();
            List<Product> found = new ArrayList<>();
            String catName = null;
            for (Category cat : cats) {
                String cn = cleanNorm(cat.name);
                if (!cn.isEmpty() && (q.contains(cn) || cn.contains(q))) { catName = cat.name; break; }
            }
            if (catName != null) {
                for (Category cat : cats) if (cat.name.equals(catName)) {
                    found.addAll(store.productsByCategory(cat.id));
                    break;
                }
            } else {
                List<String> qt = meaningfulTokens(q);
                for (Product p : all) {
                    List<String> pt = meaningfulTokens(p.name);
                    boolean any = false;
                    for (String t : qt) if (pt.contains(t)) any = true;
                    if (any && !qt.isEmpty()) found.add(p);
                }
            }
            if (found.isEmpty()) return Reply.handled("No encontré productos de «" + after + "».");
            StringBuilder sb = new StringBuilder();
            sb.append(catName != null ? "En " + catName + " hay " + found.size() : "Encontré " + found.size() + " productos");
            sb.append(":\n");
            int k = 0;
            for (Product p : found) {
                if (k++ >= 12) { sb.append("… (").append(found.size() - 12).append(" más)"); break; }
                sb.append("• ").append(p.name).append(" — ").append(Ui.money(p.price)).append("\n");
            }
            return Reply.handled(sb.toString().trim());
        }

        // Cosas de un cliente: qué llevaba, cuánto debe, cuánto ha comprado, pedidos...
        String client = extractClientFromNorm(n);
        if (client != null && !client.isEmpty() && !client.equals("el pedido") && !client.equals("mi pedido")
                && !client.equals("la cuenta") && !client.equals("el actual")) {
            List<Order> all = store.listOrders("", "all");
            String cn = norm(client);
            List<Order> mine = new ArrayList<>();
            for (Order o : all) if (norm(o.client).contains(cn)) mine.add(o);
            if (mine.isEmpty()) {
                return Reply.handled("No encontré pedidos guardados de «" + client + "».");
            }
            boolean debt = n.contains("debe") || n.contains("pendiente") || n.contains("por cobrar");
            boolean spent = n.contains("comprado") || n.contains("gastado") || n.contains("gasto") || n.contains("cuanto lleva");
            if (debt) {
                double pend = 0; int cnt = 0;
                for (Order o : mine) if ("pendiente".equals(o.status)) { pend += o.total; cnt++; }
                if (cnt == 0) return Reply.handled(cap(client) + " no debe nada: todos sus pedidos están pagados. ✔");
                return Reply.handled(cap(client) + " debe " + Ui.money(pend) + " en " + cnt + (cnt == 1 ? " pedido pendiente." : " pedidos pendientes."));
            }
            if (spent) {
                double paid = 0; int cnt = 0;
                for (Order o : mine) if ("pagado".equals(o.status)) { paid += o.total; cnt++; }
                return Reply.handled(cap(client) + " ha comprado " + Ui.money(paid) + " en " + cnt + (cnt == 1 ? " pedido pagado." : " pedidos pagados."));
            }
            if (n.contains("cuantos pedidos") || n.startsWith("pedidos de") || n.startsWith("historial de")) {
                double total = 0;
                for (Order o : mine) total += o.total;
                return Reply.handled(cap(client) + " tiene " + mine.size() + (mine.size() == 1 ? " pedido guardado" : " pedidos guardados")
                        + " por un total de " + Ui.money(total) + ". El más reciente es el #" + mine.get(0).number() + " (" + Ui.money(mine.get(0).total) + ").");
            }
            // por defecto: qué llevaba (último pedido)
            Order o = mine.get(0);
            StringBuilder sb = new StringBuilder();
            sb.append(cap(client)).append(" llevaba en su último pedido (#").append(o.number()).append(", ").append(Ui.dateShort(o.createdAt)).append("):\n");
            for (OrderItem it : o.items) {
                sb.append("• ").append(it.qty).append("× ").append(it.name).append(" — ").append(Ui.money(it.subtotal())).append("\n");
            }
            sb.append("Total: ").append(Ui.money(o.total)).append(" · ").append("pagado".equals(o.status) ? "Pagado" : "Pendiente");
            if (mine.size() > 1) sb.append("\n(Tiene ").append(mine.size() - 1).append(" pedido(s) más en el historial).");
            return Reply.handled(sb.toString());
        }
        return null;
    }

    private String extractClientFromNorm(String n) {
        String[] patterns = {
                "^que\\s+llevaba\\s+(.+)$",
                "^que\\s+lleva\\s+(.+)$",
                "^que\\s+compro\\s+(.+)$",
                "^que\\s+pidio\\s+(.+)$",
                "^cuanto\\s+debe\\s+de\\s+(.+)$",
                "^cuanto\\s+debe\\s+(.+)$",
                "^cuanto\\s+me\\s+debe\\s+(.+)$",
                "^cuanto\\s+ha\\s+comprado\\s+(.+)$",
                "^cuanto\\s+lleva\\s+comprado\\s+(.+)$",
                "^cuanto\\s+gasto\\s+(.+)$",
                "^cuanto\\s+se\\s+gasto\\s+(.+)$",
                "^cuanto\\s+lleva\\s+(.+)$",
                "^cuantos\\s+pedidos\\s+tiene\\s+(.+)$",
                "^pedidos\\s+de\\s+(.+)$",
                "^pedido\\s+de\\s+(.+)$",
                "^ultimo\\s+pedido\\s+de\\s+(.+)$",
                "^historial\\s+de\\s+(.+)$",
                "^cuenta\\s+de\\s+(.+)$"
        };
        for (String pat : patterns) {
            Matcher m = Pattern.compile(pat).matcher(n);
            if (m.matches()) {
                String c = m.group(1).trim();
                c = c.replaceFirst("\\s+(de hoy|de ayer|pendiente|pendientes|hoy|ayer|ahora)$", "").trim();
                if (c.startsWith("de ")) c = c.substring(3).trim();
                return c;
            }
        }
        return null;
    }

    private static String cap(String s) {
        if (s == null || s.isEmpty()) return s;
        return s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1);
    }

    // ------------------------------------------------------------------
    // Agregar / quitar productos
    // ------------------------------------------------------------------

    private Reply tryAddRemove(String raw, String n) {
        boolean remove = Pattern.compile("\\b(quita|quitame|quitar|resta|restame|restar|saca|sacame|sacar|elimina|eliminame|eliminar|borra|borrame|borrar|descuenta|descontame|descontar)\\b").matcher(n).find();
        boolean addVerb = Pattern.compile("\\b(pon|poneme|ponme|agrega|agregame|agregale|anade|anademe|suma|sumame|sumale|mete|meteme|carga|cargame|dame|damelo|damela|damelos|damelas|registra|registrame|apunta|apuntame|anota|anotame|quiero|necesito)\\b").matcher(n).find();
        boolean hasDigit = n.matches(".*\\b\\d+\\b.*");

        String[] segs = n.split("\\s*,\\s*|\\s*;\\s*|\\s+y\\s+|\\s+e\\s+");
        Order draft = store.getOrCreateDraft();
        boolean changed = false;
        boolean anyProductSignal = false;
        boolean anySuccess = false;
        StringBuilder ok = new StringBuilder();
        List<String> problems = new ArrayList<>();

        for (String segRaw : segs) {
            String seg = segRaw.trim();
            if (seg.isEmpty()) continue;
            String[] words = seg.split("\\s+");
            // quitar verbos iniciales
            int idx = 0;
            while (idx < words.length && LEADING_STOP.contains(words[idx])) idx++;
            if (idx >= words.length) continue;
            List<String> toks = new ArrayList<>();
            for (int i = idx; i < words.length; i++) toks.add(words[i]);
            if (toks.isEmpty()) continue;

            int qty = 1;
            boolean qtyFound = false;
            // media docena / docena / un par
            if (toks.size() >= 2 && toks.get(0).equals("media") && toks.get(1).equals("docena")) {
                qty = 6; qtyFound = true; toks = new ArrayList<>(toks.subList(2, toks.size()));
            } else if (toks.size() >= 2 && (toks.get(0).equals("un") || toks.get(0).equals("una")) && toks.get(1).equals("docena")) {
                qty = 12; qtyFound = true; toks = new ArrayList<>(toks.subList(2, toks.size()));
            } else if (!toks.isEmpty() && toks.get(0).equals("docena")) {
                qty = 12; qtyFound = true; toks = new ArrayList<>(toks.subList(1, toks.size()));
            } else if (toks.size() >= 2 && (toks.get(0).equals("un") || toks.get(0).equals("una")) && toks.get(1).equals("par")) {
                qty = 2; qtyFound = true; toks = new ArrayList<>(toks.subList(2, toks.size()));
            } else if (!toks.isEmpty()) {
                Integer nw = numberValue(toks.get(0));
                if (nw != null) {
                    qty = nw; qtyFound = true; toks = new ArrayList<>(toks.subList(1, toks.size()));
                }
            }
            if (!qtyFound) {
                for (int i = 0; i < toks.size(); i++) {
                    if (toks.get(i).matches("\\d+")) {
                        qty = Integer.parseInt(toks.get(i));
                        qtyFound = true;
                        toks.remove(i);
                        break;
                    }
                }
            }
            // "de" después de la cantidad
            while (!toks.isEmpty() && (toks.get(0).equals("de") || toks.get(0).equals("del") || toks.get(0).equals("x"))) {
                toks.remove(0);
            }
            qty = Math.max(1, Math.min(qty, 9999));

            boolean all = false;
            boolean otherAlias = false;
            boolean thisAlias = false;
            List<String> prodToks = new ArrayList<>();
            for (String t : toks) {
                if (t.equals("todo") || t.equals("toda") || t.equals("todos") || t.equals("todas")) { all = true; continue; }
                if (t.equals("otro") || t.equals("otra") || t.equals("otros") || t.equals("otras")) { otherAlias = true; continue; }
                if (ALIAS_WORDS.contains(t)) { thisAlias = true; continue; }
                if (t.equals("lo") || t.equals("la") || t.equals("el") || t.equals("los") || t.equals("las")) {
                    // "lo mismo", "la misma", "lo otro" ya se detectan por las palabras anteriores
                    continue;
                }
                prodToks.add(t);
            }

            Product target = null;
            List<Product> options = null;
            if (prodToks.isEmpty() && otherAlias) {
                problems.add("¿Cuál es «lo otro»? Dime el nombre, por ejemplo «20 de jugos».");
                anyProductSignal = true;
                continue;
            } else if (prodToks.isEmpty() && thisAlias) {
                if (lastProductId != 0) target = store.product(lastProductId);
                if (target == null) {
                    problems.add("¿A qué producto te refieres con «esto»? Dime su nombre.");
                    anyProductSignal = true;
                    continue;
                }
            } else if (prodToks.isEmpty()) {
                continue;
            } else {
                Match m = matchProduct(join(prodToks));
                if (m.product != null) {
                    target = m.product;
                } else if (!m.options.isEmpty()) {
                    options = m.options;
                    anyProductSignal = true;
                    problems.add("Hay varias opciones para «" + join(prodToks) + "»: " + optionsText(m.options) + ". ¿Cuál?");
                    continue;
                } else {
                    if (addVerb || remove || qtyFound) {
                        problems.add("No encontré «" + join(prodToks) + "» en el catálogo.");
                        // si claramente parecía un producto, lo marcamos para responder; si no, dejamos que la IA responda
                        if (seg.matches(".*\\d+.*") || remove) anyProductSignal = true;
                    }
                    continue;
                }
            }
            if (target == null) continue;
            anyProductSignal = true;
            long pid = target.id;
            int current = store.draftQty(draft.id, pid);
            if (remove) {
                if (current <= 0) {
                    problems.add("No había " + target.name + " en el pedido.");
                    continue;
                }
                int delta = all ? -current : -Math.min(qty, current);
                int after = store.addItem(draft.id, pid, delta);
                changed = true; anySuccess = true; lastProductId = pid;
                if (after == 0) appendLine(ok, "Quité " + target.name + " completo.");
                else appendLine(ok, "Quité " + Math.min(qty, current) + "× " + target.name + " (quedan " + after + ").");
            } else {
                int after = store.addItem(draft.id, pid, qty);
                changed = true; anySuccess = true; lastProductId = pid;
                appendLine(ok, "Agregué " + qty + "× " + target.name + " (van " + after + ").");
            }
        }

        if (!changed && problems.isEmpty()) {
            return null; // no era comando de pedido: que responda la IA
        }
        if (!changed) {
            // hubo problema(s) pero nada se modificó
            if (anyProductSignal || addVerb || remove) {
                String msg = joinLines(problems);
                if (!remove && (addVerb || hasDigit) && !anyProductSignal) return null;
                return Reply.handled(msg + "\n" + (remove ? "Ejemplo: «quita 2 fresas»." : "Ejemplo: «3 manzanas verdes y 2 fresas»."));
            }
            return null;
        }
        draft = store.getOrCreateDraft();
        host.onBrainChanged();
        StringBuilder out = new StringBuilder();
        out.append(ok.toString().trim());
        if (!problems.isEmpty()) out.append("\n").append(joinLines(problems));
        out.append("\nTotal del pedido: ").append(Ui.money(draft.total)).append(".");
        Reply r = Reply.handled(out.toString());
        r.changed = true;
        return r;
    }

    private static Integer numberValue(String tok) {
        if (tok == null) return null;
        if (tok.matches("\\d+")) {
            try { return Integer.parseInt(tok); } catch (Exception e) { return null; }
        }
        return NUM_WORDS.get(tok);
    }

    private static String join(List<String> toks) {
        StringBuilder sb = new StringBuilder();
        for (String t : toks) { if (sb.length() > 0) sb.append(' '); sb.append(t); }
        return sb.toString();
    }

    private static void appendLine(StringBuilder sb, String line) {
        if (sb.length() > 0) sb.append('\n');
        sb.append(line);
    }

    private static String joinLines(List<String> lines) {
        StringBuilder sb = new StringBuilder();
        for (String l : lines) { if (sb.length() > 0) sb.append('\n'); sb.append(l); }
        return sb.toString();
    }
}
