package ru.astrainteractive.astralibs.skin.model

public sealed class SkinLookupError(message: String, cause: Throwable) : Exception(message, cause)

public class SkinApiIncompatibleError(cause: Throwable) :
    SkinLookupError("The skin plugin has an incompatible API", cause)

public class SkinApiDisabledError(cause: Throwable) :
    SkinLookupError("The skin plugin API is not enabled", cause)

public class SkinRequestError(cause: Throwable) :
    SkinLookupError("The skin plugin could not request the skin", cause)

public class SkinUnknownError(cause: Throwable) :
    SkinLookupError("The skin plugin failed to find the skin", cause)
