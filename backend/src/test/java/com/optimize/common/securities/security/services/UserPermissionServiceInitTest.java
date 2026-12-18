package com.optimize.common.securities.security.services;

import com.optimize.common.securities.config.ProfileProperties;
import com.optimize.common.securities.repository.UserPermissionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.FileSystemResource;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;

class UserPermissionServiceInitTest {

    @Test
    void profileWithoutPermissionEntryIsSkippedInsteadOfCrashing() {
        ProfileProperties properties = new ProfileProperties();
        ProfileProperties.AutoInit autoInit = new ProfileProperties.AutoInit();
        autoInit.setEnabled(true);
        properties.setAutoInitialize(autoInit);
        properties.setPermissions("ROLE_USER");
        properties.setProfiles("USER,CASHIER");
        properties.getProfilPermissions().put("USER", "ROLE_USER");

        UserPermissionService service = new UserPermissionService(mock(UserPermissionRepository.class), properties);

        assertThatCode(service::initPermissions).doesNotThrowAnyException();
    }

    /** Chaque profil déclaré doit avoir ses permissions dans src/main/resources/application.yml (le fichier de test le masque sur le classpath). */
    @Test
    void everyDeclaredProfileHasPermissionsInApplicationYml() throws Exception {
        List<PropertySource<?>> sources = new YamlPropertySourceLoader()
                .load("application", new FileSystemResource("src/main/resources/application.yml"));
        StandardEnvironment environment = new StandardEnvironment();
        sources.forEach(environment.getPropertySources()::addLast);
        String declared = environment.getProperty("security.config.profiles");
        assertThat(declared).as("security.config.profiles").isNotBlank();
        java.util.Map<String, String> permissions = Binder.get(environment)
                .bind("security.config.profil-permissions",
                        org.springframework.boot.context.properties.bind.Bindable.mapOf(String.class, String.class))
                .get();

        List<String> profiles = Arrays.stream(declared.split(",")).map(String::trim).toList();

        assertThat(profiles).contains("CASHIER");
        assertThat(permissions.keySet()).containsAll(profiles);
    }
}
