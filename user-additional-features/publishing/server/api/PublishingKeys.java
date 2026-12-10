package pixelstudios.addons.publishing.api;

/**
 * Names of fields in saved JSON, requests and replies: the fields only publishing uses.
 * Each is the exact text on disk and on the wire, so changing a value changes the saved format.
 */
public final class PublishingKeys {
    private PublishingKeys() {}

    public static final String ACCESS_EXPIRES = "access_expires", ACCESS_TOKEN = "access_token", ACCESS_TYPE = "access_type";
    public static final String AUTH_URL = "auth_url", CANCEL = "cancel", CAPTION_TEMPLATE = "caption_template", CATEGORY_ID = "categoryId";
    public static final String CHECKED = "checked", CODE = "code", CODE_CHALLENGE = "code_challenge";
    public static final String CODE_CHALLENGE_METHOD = "code_challenge_method", CODE_VERIFIER = "code_verifier";
    public static final String COMMENTS_COUNT = "comments_count", CONNECTED = "connected", CONTAINS_SYNTHETIC_MEDIA = "containsSyntheticMedia";
    public static final String ERROR_DESCRIPTION = "error_description", EXPIRES_IN = "expires_in", EXPIRES_SOON = "expires_soon";
    public static final String FAILURE_REASON = "failureReason", FETCHED = "fetched", GRANT_TYPE = "grant_type", HAS_CLIENT = "has_client";
    public static final String INSIGHTS_ERROR = "insights_error", LIKE_COUNT = "like_count", MADE_FOR_KIDS = "made_for_kids";
    public static final String MEDIA_ID = "media_id", MINE = "mine", PIXEL_STUDIOS_CHUNK = "PIXEL_STUDIOS_CHUNK", PRIVACY = "privacy";
    public static final String PRIVACY_STATUS = "privacyStatus", PUBLISH_AT = "publish_at", PUBLISH_AT_2 = "publishAt";
    public static final String REDIRECT_URI = "redirect_uri", REJECTION_REASON = "rejectionReason", RESPONSE_TYPE = "response_type";
    public static final String SELF_DECLARED_MADE_FOR_KIDS = "selfDeclaredMadeForKids", SNIPPET = "snippet", STATISTICS = "statistics";
    public static final String STATUS_CODE = "status_code", SYNTHETIC = "synthetic", THUMBNAIL_ERROR = "thumbnail_error";
    public static final String TOKEN_AGE_DAYS = "token_age_days", TOKEN_LIFETIME_DAYS = "token_lifetime_days", TOKEN_SAVED = "token_saved";
    public static final String TOTAL_VALUE = "total_value", UPLOAD_STATUS = "upload_status", UPLOAD_STATUS_2 = "uploadStatus", URI = "uri";
    public static final String YOUTUBE_CLIENT = "youtube_client", YOUTUBE_KIND = "youtube_kind", YT_CATEGORY = "yt_category";
    public static final String YT_DESCRIPTION_TEMPLATE = "yt_description_template", YT_MADE_FOR_KIDS = "yt_made_for_kids";
    public static final String YT_PRIVACY = "yt_privacy", YT_SYNTHETIC = "yt_synthetic", YT_TAGS = "yt_tags";
    public static final String YT_TITLE_TEMPLATE = "yt_title_template";
}
