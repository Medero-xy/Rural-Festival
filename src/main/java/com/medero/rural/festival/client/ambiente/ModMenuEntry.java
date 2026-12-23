package com.medero.rural.festival.client.ambiente;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

/** O botão de configurar do Rural Festival no ModMenu (só é usado se o ModMenu estiver instalado). */
public final class ModMenuEntry implements ModMenuApi {

    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return AmbienteScreen::new;
    }
}
