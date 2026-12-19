package dev.flags.nationality;

/**
 * Result of a geolocation lookup for one IP address.
 *
 * @param countryCode ISO 3166-1 alpha-2 code, e.g. "ID", "FR". Always upper-case.
 * @param countryName Human-readable country name, e.g. "Indonesia".
 * @param lookedUpAt  Epoch millis when this result was obtained (used for cache TTL).
 * @param fallback    True if this is a placeholder result (lookup failed / skipped),
 *                    so callers can decide whether to retry sooner than the normal TTL.
 */
public record CountryInfo(String countryCode, String countryName, long lookedUpAt, boolean fallback) {

    public static CountryInfo fallback(String code, String name) {
        return new CountryInfo(code, name, System.currentTimeMillis(), true);
    }

    public static CountryInfo of(String code, String name) {
        return new CountryInfo(code, name, System.currentTimeMillis(), false);
    }

    public boolean isExpired(long ttlMillis) {
        return System.currentTimeMillis() - lookedUpAt > ttlMillis;
    }
}
