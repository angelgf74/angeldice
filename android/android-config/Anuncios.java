package es.angelgf.angeldice;

import android.app.Activity;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.os.Build;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.gms.ads.AdError;
import com.google.android.gms.ads.AdListener;
import com.google.android.gms.ads.AdRequest;
import com.google.android.gms.ads.AdSize;
import com.google.android.gms.ads.AdView;
import com.google.android.gms.ads.AgeRestrictedTreatment;
import com.google.android.gms.ads.FullScreenContentCallback;
import com.google.android.gms.ads.LoadAdError;
import com.google.android.gms.ads.MobileAds;
import com.google.android.gms.ads.RequestConfiguration;
import com.google.android.gms.ads.interstitial.InterstitialAd;
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback;
import com.google.android.ump.ConsentDebugSettings;
import com.google.android.ump.ConsentInformation;
import com.google.android.ump.ConsentRequestParameters;
import com.google.android.ump.UserMessagingPlatform;

import org.apache.cordova.CallbackContext;
import org.apache.cordova.CordovaPlugin;
import org.apache.cordova.PluginResult;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Anuncios de AdMob y consentimiento (UMP) con el SDK de Google directamente, sin plugin
 * de terceros. Las dependencias están en android-config/build-extras.gradle y el ID de la
 * app de AdMob en config.xml (meta-data APPLICATION_ID).
 *
 * Acciones (cordova.exec(..., "Anuncios", accion, [...])):
 *   iniciar({ dispositivosPrueba, tratamientoEdad, clasificacionMaxima,
 *             simularEEE, dispositivosPruebaConsentimiento })
 *       Pide el consentimiento, muestra el formulario si hace falta e inicia el SDK si se
 *       pueden pedir anuncios. Responde con el estado: { puedePedirAnuncios,
 *       estadoConsentimiento, opcionesPrivacidadRequeridas, error }.
 *   opcionesPrivacidad()
 *       Abre el formulario para cambiar la respuesta y responde con el estado nuevo.
 *   banner(idBloque, tamano)
 *       Banner inferior superpuesto al WebView, por encima de la barra de navegación.
 *       Devuelve eventos: { evento: "cargado", alto } (en dp) o { evento: "error", error }.
 *   ocultarBanner() / mostrarBanner()
 *       Lo esconde o lo vuelve a enseñar sin destruirlo (con el teclado abierto). Si se
 *       oculta antes de que cargue, se queda oculto al cargar.
 *   cargarIntersticial(idBloque)
 *       Deja precargado el anuncio a pantalla completa. Tras cerrarse uno, carga el siguiente.
 *   mostrarIntersticial()
 *       Lo enseña si está cargado. Responde false si no había o no se pudo enseñar; si se
 *       enseña, responde "mostrado" al abrirse y "cerrado" cuando el jugador lo cierra
 *       (el juego espera al cierre para sacar el diálogo «Jugar»).
 *   reiniciarConsentimiento()
 *       Olvida el consentimiento. Solo para pruebas.
 *
 * Es la clase de Conversor de Unidades (que viene de CalcIMC, Sudoku, TresEnRayaAndroid y
 * ScanBarCodeAGF, sin el anuncio recompensado) con el aviso de cierre del intersticial:
 * si se arregla algo común en una, pasarlo a las otras.
 *
 * Fuente de verdad: android-config/Anuncios.java. El hook copy-android-config.js lo copia
 * a platforms/android/app/src/main/java/es/angelgf/angeldice/ antes de cada build.
 */
public class Anuncios extends CordovaPlugin {

    private static final String ETIQUETA = "Anuncios";

    // Unidades de prueba oficiales de Google. La build de depuración (AngelDice_dev) las usa
    // siempre en lugar de las que llegan de JS, para no generar impresiones ni clics
    // en anuncios reales de la propia cuenta (tráfico no válido). También las usa una
    // release instalada por USB para probarla (conUnidadesDePrueba). La instalada desde una
    // tienda no cambia.
    private static final String BANNER_PRUEBA = "ca-app-pub-3940256099942544/9214589741";
    private static final String INTERSTICIAL_PRUEBA = "ca-app-pub-3940256099942544/1033173712";

    private final AtomicBoolean sdkIniciado = new AtomicBoolean(false);
    private ConsentInformation consentimiento;
    private JSONObject opcionesDeInicio = new JSONObject();
    private Boolean unidadesDePrueba;
    private AdView banner;
    private String idBanner = "";
    private String tamanoBanner = "";
    private CallbackContext respuestaBanner;
    private boolean bannerOculto;
    private int anchoDeLaPantallaDp;
    private InterstitialAd intersticial;
    private String idIntersticial = "";
    private boolean cargandoIntersticial;

    @Override
    public boolean execute(String accion, JSONArray argumentos, final CallbackContext respuesta) {
        final Activity actividad = cordova.getActivity();
        switch (accion) {
            case "iniciar": {
                JSONObject leidas = argumentos.optJSONObject(0);
                opcionesDeInicio = leidas != null ? leidas : new JSONObject();
                actividad.runOnUiThread(() -> iniciar(actividad, respuesta));
                return true;
            }
            case "opcionesPrivacidad":
                actividad.runOnUiThread(() ->
                        UserMessagingPlatform.showPrivacyOptionsForm(actividad, errorFormulario -> {
                            String error = null;
                            if (errorFormulario != null) {
                                error = errorFormulario.getErrorCode() + ": " + errorFormulario.getMessage();
                                Log.w(ETIQUETA, "Opciones de privacidad: error " + error);
                            }
                            terminarInicio(actividad, respuesta, error);
                        }));
                return true;
            case "banner": {
                final String idBloque = conUnidadesDePrueba(actividad) ? BANNER_PRUEBA : argumentos.optString(0, "");
                final String tamano = argumentos.optString(1, "");
                actividad.runOnUiThread(() -> mostrarBanner(actividad, idBloque, tamano, respuesta));
                return true;
            }
            case "ocultarBanner":
            case "mostrarBanner": {
                final boolean visible = "mostrarBanner".equals(accion);
                actividad.runOnUiThread(() -> {
                    bannerOculto = !visible;
                    if (banner != null) {
                        banner.setVisibility(visible ? View.VISIBLE : View.GONE);
                    }
                });
                respuesta.success();
                return true;
            }
            case "cargarIntersticial":
                idIntersticial = conUnidadesDePrueba(actividad) ? INTERSTICIAL_PRUEBA : argumentos.optString(0, "");
                actividad.runOnUiThread(() -> cargarIntersticial(actividad));
                respuesta.success();
                return true;
            case "mostrarIntersticial":
                actividad.runOnUiThread(() -> mostrarIntersticial(actividad, respuesta));
                return true;
            case "reiniciarConsentimiento":
                UserMessagingPlatform.getConsentInformation(actividad).reset();
                respuesta.success();
                return true;
            default:
                return false;
        }
    }

    // ── Consentimiento ───────────────────────────────────────────────────────────────

    private void iniciar(final Activity actividad, final CallbackContext respuesta) {
        ConsentRequestParameters.Builder parametros = new ConsentRequestParameters.Builder();

        // A un público infantil no se le pide consentimiento: Google pide marcar la
        // petición para que UMP no muestre el formulario.
        if ("CHILD".equals(opcionesDeInicio.optString("tratamientoEdad", ""))) {
            parametros.setTagForUnderAgeOfConsent(true);
        }

        List<String> dispositivosConsentimiento =
                listaDeTextos(opcionesDeInicio.optJSONArray("dispositivosPruebaConsentimiento"));
        if (!dispositivosConsentimiento.isEmpty()) {
            ConsentDebugSettings.Builder depuracion = new ConsentDebugSettings.Builder(actividad);
            if (opcionesDeInicio.optBoolean("simularEEE", false)) {
                depuracion.setDebugGeography(ConsentDebugSettings.DebugGeography.DEBUG_GEOGRAPHY_EEA);
            }
            for (String id : dispositivosConsentimiento) {
                depuracion.addTestDeviceHashedId(id);
            }
            parametros.setConsentDebugSettings(depuracion.build());
        }

        consentimiento = UserMessagingPlatform.getConsentInformation(actividad);
        consentimiento.requestConsentInfoUpdate(
                actividad,
                parametros.build(),
                () -> UserMessagingPlatform.loadAndShowConsentFormIfRequired(actividad, errorFormulario -> {
                    String error = null;
                    if (errorFormulario != null) {
                        error = errorFormulario.getErrorCode() + ": " + errorFormulario.getMessage();
                        Log.w(ETIQUETA, "Consentimiento: error del formulario " + error);
                    }
                    terminarInicio(actividad, respuesta, error);
                }),
                errorPeticion -> {
                    String error = errorPeticion.getErrorCode() + ": " + errorPeticion.getMessage();
                    Log.w(ETIQUETA, "Consentimiento: error al actualizar " + error);
                    // Con error, canRequestAds() refleja el consentimiento de la sesión anterior.
                    terminarInicio(actividad, respuesta, error);
                });
    }

    /** Responde con el estado del consentimiento e inicia el SDK la primera vez que se puede. */
    /**
     * ¿Se piden las unidades de prueba en lugar de las que llegan de JS? Siempre en la build
     * de depuración, y también en una release instalada por USB para probarla.
     */
    private boolean conUnidadesDePrueba(Activity actividad) {
        if (unidadesDePrueba == null) {
            unidadesDePrueba = BuildConfig.DEBUG || sinInstalador(actividad);
        }
        return unidadesDePrueba;
    }

    /**
     * La copia no tiene instalador registrado, o es el de adb: se instaló por USB para
     * probarla y no desde una tienda. Ante la duda responde false (anuncios reales).
     */
    @SuppressWarnings("deprecation")
    private static boolean sinInstalador(Activity actividad) {
        String instalador;
        try {
            PackageManager paquetes = actividad.getPackageManager();
            String paquete = actividad.getPackageName();
            instalador = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                    ? paquetes.getInstallSourceInfo(paquete).getInstallingPackageName()
                    : paquetes.getInstallerPackageName(paquete);
        } catch (PackageManager.NameNotFoundException | RuntimeException e) {
            Log.w(ETIQUETA, "Instalador: no se pudo leer", e);
            return false;
        }
        boolean sin = instalador == null || instalador.isEmpty() || "com.android.shell".equals(instalador);
        Log.i(ETIQUETA, "Instalador: " + instalador + (sin ? " (anuncios de prueba)" : ""));
        return sin;
    }

    private void terminarInicio(final Activity actividad, final CallbackContext respuesta, final String error) {
        if (consentimiento == null) {
            consentimiento = UserMessagingPlatform.getConsentInformation(actividad);
        }
        final boolean puedePedir = consentimiento.canRequestAds();
        Log.i(ETIQUETA, "Consentimiento: puedePedirAnuncios=" + puedePedir
                + " estado=" + consentimiento.getConsentStatus()
                + " opcionesPrivacidad=" + consentimiento.getPrivacyOptionsRequirementStatus());

        final JSONObject estado = new JSONObject();
        try {
            estado.put("puedePedirAnuncios", puedePedir);
            estado.put("estadoConsentimiento", consentimiento.getConsentStatus());
            estado.put("opcionesPrivacidadRequeridas", consentimiento.getPrivacyOptionsRequirementStatus()
                    == ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED);
            estado.put("error", error == null ? JSONObject.NULL : error);
        } catch (JSONException e) {
            respuesta.error(e.getMessage());
            return;
        }

        if (!puedePedir || sdkIniciado.getAndSet(true)) {
            respuesta.success(estado);
            return;
        }

        // La configuración de las peticiones va antes de iniciar el SDK.
        RequestConfiguration.Builder configuracion = MobileAds.getRequestConfiguration().toBuilder()
                .setTestDeviceIds(listaDeTextos(opcionesDeInicio.optJSONArray("dispositivosPrueba")));
        String tratamientoEdad = opcionesDeInicio.optString("tratamientoEdad", "");
        if ("CHILD".equals(tratamientoEdad)) {
            configuracion.setAgeRestrictedTreatment(AgeRestrictedTreatment.CHILD);
        } else if ("TEEN".equals(tratamientoEdad)) {
            configuracion.setAgeRestrictedTreatment(AgeRestrictedTreatment.TEEN);
        }
        String clasificacionMaxima = opcionesDeInicio.optString("clasificacionMaxima", "");
        if (!clasificacionMaxima.isEmpty()) {
            configuracion.setMaxAdContentRating(clasificacionMaxima);
        }
        MobileAds.setRequestConfiguration(configuracion.build());

        // Google recomienda iniciar el SDK fuera del hilo principal.
        new Thread(() -> {
            MobileAds.initialize(actividad, estadoInicio -> { });
            Log.i(ETIQUETA, "SDK " + MobileAds.getVersion() + " iniciado");
            respuesta.success(estado);
        }).start();
    }

    // ── Banner ───────────────────────────────────────────────────────────────────────

    @SuppressWarnings("deprecation")
    private void mostrarBanner(final Activity actividad, String idBloque, String tamano,
                               final CallbackContext respuesta) {
        destruirBanner();
        idBanner = idBloque;
        tamanoBanner = tamano;
        respuestaBanner = respuesta;
        anchoDeLaPantallaDp = actividad.getResources().getConfiguration().screenWidthDp;

        final ViewGroup contenido = actividad.findViewById(android.R.id.content);
        DisplayMetrics metricas = actividad.getResources().getDisplayMetrics();
        // La vista de contenido llega hasta los bordes de la pantalla (edge-to-edge): el
        // banner se queda dentro de la zona libre de barras del sistema y de la cámara.
        Insets margenes = margenesDelSistema(actividad);
        int anchoPx = (contenido.getWidth() > 0 ? contenido.getWidth() : metricas.widthPixels)
                - margenes.left - margenes.right;
        int anchoDp = (int) (anchoPx / metricas.density);

        // "grande": el que usa hoy la documentación de Google (hasta el 20 % del alto de la
        // pantalla, entre 50 y 150 dp). Por defecto, el adaptativo normal: obsoleto desde la
        // 25.0.0 del SDK, pero de la mitad de alto y sin sustituto equivalente.
        final AdSize elegido = "grande".equals(tamano)
                ? AdSize.getLargeAnchoredAdaptiveBannerAdSize(actividad, anchoDp)
                : AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(actividad, anchoDp);

        banner = new AdView(actividad);
        banner.setAdUnitId(idBloque);
        banner.setAdSize(elegido);
        banner.setAdListener(new AdListener() {
            @Override
            public void onAdLoaded() {
                AdSize real = banner != null && banner.getAdSize() != null ? banner.getAdSize() : elegido;
                Log.i(ETIQUETA, "Banner: cargado, alto=" + real.getHeight() + "dp");
                enviarEvento(respuesta, "cargado", real.getHeight(), null);
            }

            @Override
            public void onAdFailedToLoad(@NonNull LoadAdError errorCarga) {
                String error = errorCarga.getCode() + ": " + errorCarga.getMessage();
                Log.w(ETIQUETA, "Banner: no cargó " + error);
                enviarEvento(respuesta, "error", 0, error);
            }
        });

        // Superpuesto al final de la ventana, por encima de la barra de navegación.
        FrameLayout.LayoutParams posicion = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        posicion.setMargins(margenes.left, 0, margenes.right, margenes.bottom);
        banner.setVisibility(bannerOculto ? View.GONE : View.VISIBLE);
        contenido.addView(banner, posicion);

        banner.loadAd(new AdRequest.Builder().build());
    }

    private static Insets margenesDelSistema(Activity actividad) {
        View raiz = actividad.getWindow().getDecorView();
        WindowInsetsCompat margenes = ViewCompat.getRootWindowInsets(raiz);
        if (margenes == null) {
            return Insets.NONE;
        }
        // Los mismos tipos que usa CordovaActivity para el margen del WebView.
        return margenes.getInsets(
                WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
    }

    private static void enviarEvento(CallbackContext respuesta, String evento, int alto, String error) {
        JSONObject datos = new JSONObject();
        try {
            datos.put("evento", evento);
            datos.put("alto", alto);
            datos.put("error", error == null ? JSONObject.NULL : error);
        } catch (JSONException e) {
            return;
        }
        PluginResult resultado = new PluginResult(PluginResult.Status.OK, datos);
        resultado.setKeepCallback(true);
        respuesta.sendPluginResult(resultado);
    }

    private void destruirBanner() {
        if (banner == null) {
            return;
        }
        View padre = (View) banner.getParent();
        if (padre instanceof ViewGroup) {
            ((ViewGroup) padre).removeView(banner);
        }
        banner.destroy();
        banner = null;
    }

    // ── Intersticial ─────────────────────────────────────────────────────────────────

    private void cargarIntersticial(final Activity actividad) {
        if (idIntersticial.isEmpty() || intersticial != null || cargandoIntersticial) {
            return;
        }
        cargandoIntersticial = true;
        InterstitialAd.load(actividad, idIntersticial, new AdRequest.Builder().build(),
                new InterstitialAdLoadCallback() {
                    @Override
                    public void onAdLoaded(@NonNull InterstitialAd cargado) {
                        cargandoIntersticial = false;
                        intersticial = cargado;
                        Log.i(ETIQUETA, "Intersticial: cargado");
                    }

                    @Override
                    public void onAdFailedToLoad(@NonNull LoadAdError errorCarga) {
                        cargandoIntersticial = false;
                        intersticial = null;
                        Log.w(ETIQUETA, "Intersticial: no cargó " + errorCarga.getCode()
                                + ": " + errorCarga.getMessage());
                    }
                });
    }

    private void mostrarIntersticial(final Activity actividad, final CallbackContext respuesta) {
        if (intersticial == null) {
            // Aún no está listo: se deja cargando para el próximo intento.
            cargarIntersticial(actividad);
            respuesta.sendPluginResult(new PluginResult(PluginResult.Status.OK, false));
            return;
        }
        final InterstitialAd actual = intersticial;
        intersticial = null;      // cada anuncio se enseña una sola vez
        actual.setFullScreenContentCallback(new FullScreenContentCallback() {
            @Override
            public void onAdShowedFullScreenContent() {
                Log.i(ETIQUETA, "Intersticial: mostrado");
                PluginResult resultado = new PluginResult(PluginResult.Status.OK, "mostrado");
                resultado.setKeepCallback(true);    // falta avisar del cierre
                respuesta.sendPluginResult(resultado);
            }

            @Override
            public void onAdFailedToShowFullScreenContent(@NonNull AdError errorMostrar) {
                Log.w(ETIQUETA, "Intersticial: no se pudo mostrar " + errorMostrar.getCode()
                        + ": " + errorMostrar.getMessage());
                respuesta.sendPluginResult(new PluginResult(PluginResult.Status.OK, false));
                cargarIntersticial(actividad);
            }

            @Override
            public void onAdDismissedFullScreenContent() {
                Log.i(ETIQUETA, "Intersticial: cerrado");
                respuesta.sendPluginResult(new PluginResult(PluginResult.Status.OK, "cerrado"));
                cargarIntersticial(actividad);
            }
        });
        actual.show(actividad);
    }

    // ── Ciclo de vida ────────────────────────────────────────────────────────────────

    /**
     * El banner adaptativo se calcula para un ancho: al girar el móvil o dividir la pantalla
     * hay que crearlo de nuevo, con el ancho y el margen inferior que tocan ahora.
     */
    @Override
    public void onConfigurationChanged(Configuration nueva) {
        super.onConfigurationChanged(nueva);
        if (banner == null || nueva.screenWidthDp == anchoDeLaPantallaDp) {
            return;
        }
        final Activity actividad = cordova.getActivity();
        final ViewGroup contenido = actividad.findViewById(android.R.id.content);
        // Tras el siguiente paso de diseño, para medir ya con el tamaño nuevo.
        contenido.post(() -> mostrarBanner(actividad, idBanner, tamanoBanner, respuestaBanner));
    }

    @Override
    public void onPause(boolean multitarea) {
        if (banner != null) {
            banner.pause();
        }
        super.onPause(multitarea);
    }

    @Override
    public void onResume(boolean multitarea) {
        super.onResume(multitarea);
        if (banner != null) {
            banner.resume();
        }
    }

    @Override
    public void onDestroy() {
        destruirBanner();
        intersticial = null;
        super.onDestroy();
    }

    private static List<String> listaDeTextos(JSONArray valores) {
        List<String> lista = new ArrayList<>();
        if (valores != null) {
            for (int i = 0; i < valores.length(); i++) {
                String valor = valores.optString(i, "");
                if (!valor.isEmpty()) {
                    lista.add(valor);
                }
            }
        }
        return lista;
    }
}
