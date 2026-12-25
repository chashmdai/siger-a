package cl.nexbyte.sigera;

import java.util.concurrent.TimeUnit;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Archivos de la interfaz (1.0.8, D113). Vite les pone en el nombre la huella de su contenido: un archivo con el mismo
 * nombre es siempre el mismo, asi que el navegador lo guarda y no lo vuelve a descargar en cada ingreso. index.html y toda
 * respuesta de /api conservan "no-store" (Spring Security): una actualizacion se ve en la siguiente carga y ningun dato de
 * expedientes queda en el navegador.
 */
@Configuration
public class StaticAssets implements WebMvcConfigurer {
    @Override public void addResourceHandlers(ResourceHandlerRegistry registry){
        registry.addResourceHandler("/assets/**").addResourceLocations("classpath:/static/assets/")
            .setCacheControl(CacheControl.maxAge(365,TimeUnit.DAYS).cachePublic().immutable());
    }
}
