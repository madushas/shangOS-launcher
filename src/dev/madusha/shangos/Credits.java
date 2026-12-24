package dev.madusha.shangos;

/**
 * Everything third-party that ships in, or is used by, the app, with its licence as an SPDX
 * identifier (https://spdx.org/licenses/). The app contains no third-party code libraries: the list
 * is assets, data and the project this one started from. Keep it in step with NOTICE.md. SPDX
 * identifiers and URLs are technical values; names, authors and descriptions are string resources.
 */
final class Credits {
    private Credits() {}

    static final class Credit {
        final int name, author, use;
        final String spdx, url;

        /** Raw resource holding the licence text (or notice) to show in full. */
        final int text;

        Credit(int name, int author, String spdx, String url, int use, int text) {
            this.name = name;
            this.author = author;
            this.spdx = spdx;
            this.url = url;
            this.use = use;
            this.text = text;
        }
    }

    static final Credit[] ALL = {
        new Credit(
                R.string.credit_shangos_name,
                R.string.credit_shangos_author,
                "MIT",
                "https://github.com/madushas/shangos-launcher",
                R.string.credit_shangos_use,
                R.raw.license_mit),
        new Credit(
                R.string.credit_luma_tv_name,
                R.string.credit_luma_tv_author,
                "MIT",
                "https://github.com/0xProbabillity/luma-tv",
                R.string.credit_luma_tv_use,
                R.raw.license_mit),
        new Credit(
                R.string.credit_pexels_name,
                R.string.credit_pexels_author,
                "Pexels License",
                "https://www.pexels.com/license/",
                R.string.credit_pexels_use,
                R.raw.license_pexels),
        new Credit(
                R.string.credit_open_meteo_name,
                R.string.credit_open_meteo_author,
                "CC-BY-4.0",
                "https://open-meteo.com",
                R.string.credit_open_meteo_use,
                R.raw.license_ccby),
        new Credit(
                R.string.credit_inter_name,
                R.string.credit_inter_author,
                "OFL-1.1",
                "https://github.com/rsms/inter",
                R.string.credit_inter_use,
                R.raw.license_ofl),
        new Credit(
                R.string.credit_atkinson_name,
                R.string.credit_atkinson_author,
                "OFL-1.1",
                "https://github.com/googlefonts/atkinson-hyperlegible-next",
                R.string.credit_atkinson_use,
                R.raw.license_ofl),
        new Credit(
                R.string.credit_noto_sinhala_name,
                R.string.credit_noto_sinhala_author,
                "OFL-1.1",
                "https://github.com/notofonts/sinhala",
                R.string.credit_noto_sinhala_use,
                R.raw.license_ofl),
        new Credit(
                R.string.credit_noto_tamil_name,
                R.string.credit_noto_tamil_author,
                "OFL-1.1",
                "https://github.com/notofonts/tamil",
                R.string.credit_noto_tamil_use,
                R.raw.license_ofl),
        new Credit(
                R.string.credit_geonames_name,
                R.string.credit_geonames_author,
                "CC-BY-4.0",
                "https://www.geonames.org",
                R.string.credit_geonames_use,
                R.raw.license_ccby),
        new Credit(
                R.string.credit_iana_name,
                R.string.credit_iana_author,
                "Public domain",
                "https://www.iana.org/time-zones",
                R.string.credit_iana_use,
                R.raw.license_pd),
        new Credit(
                R.string.credit_roboto_name,
                R.string.credit_roboto_author,
                "Apache-2.0",
                "https://github.com/googlefonts/roboto",
                R.string.credit_roboto_use,
                R.raw.license_apache),
    };
}
