package com.sprintel.main.config;

// Intentionally empty.
//
// The former RestTemplateConfig marker class was deleted: the RestTemplate bean stack was
// retired in the Spring Boot 3.4 migration (RestTemplate is in maintenance mode since Spring
// Framework 6.1 and RestTemplateBuilder's int-based timeout setters no longer exist) and a
// do-nothing class with a package-private constructor only produced dead code that still had to
// be compiled, formatted and covered by the JaCoCo gate.
//
// Outbound HTTP calls go exclusively through the RestClient bean declared in
// com.sprintel.main.config.RestClientConfig, whose timeouts come from
// com.sprintel.main.config.HttpClientTimeouts. Do not reintroduce RestTemplate: the enforcer's
// bannedDependencies execution allows it only via explicit review, and two parallel client
// stacks mean two timeout configurations that can drift apart.
