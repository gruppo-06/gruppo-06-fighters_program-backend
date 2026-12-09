package it.fightersprogram.progression.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import it.fightersprogram.progression.BattlePassProperties;

@Configuration
@EnableConfigurationProperties(BattlePassProperties.class)
class BattlePassConfiguration {
}
