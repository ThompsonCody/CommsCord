package com.overdrive.app.model

import com.overdrive.app.R

internal data class RegionalPhoto(val image: ArtworkImageRef, val credit: String, val source: String) {
    companion object {
        private val photos = mapOf(
            "ca-bc-shuswap" to RegionalPhoto(
                ArtworkImageRef(
                    "https://thumb.wikimedia.org/wikipedia/commons/thumb/c/ce/Shuswap_Lake_near_Salmon_Arm.jpg/960px-Shuswap_Lake_near_Salmon_Arm.jpg",
                    R.string.artwork_region_shuswap,
                    R.drawable.region_shuswap,
                ),
                "Florian Fuchs",
                "https://commons.wikimedia.org/wiki/File:Shuswap_Lake_near_Salmon_Arm.jpg",
            ),
            "ca-bc-metro-vancouver" to RegionalPhoto(
                ArtworkImageRef(
                    "https://upload.wikimedia.org/wikipedia/commons/thumb/2/27/Vancouver_Burrard_Inlet.jpg/960px-Vancouver_Burrard_Inlet.jpg",
                    R.string.artwork_region_vancouver,
                    R.drawable.region_vancouver,
                ),
                "ItzaFineDay",
                "https://commons.wikimedia.org/wiki/File:Vancouver_Burrard_Inlet.jpg",
            ),
            "ca-bc-fraser-valley" to RegionalPhoto(
                ArtworkImageRef(
                    "https://thumb.wikimedia.org/wikipedia/commons/thumb/a/a7/Fraser_River_-_panoramio.jpg/960px-Fraser_River_-_panoramio.jpg",
                    R.string.artwork_region_fraser,
                    R.drawable.region_fraser,
                ),
                "Jack Borno",
                "https://commons.wikimedia.org/wiki/File:Fraser_River_-_panoramio.jpg",
            ),
            "ca-bc-okanagan" to RegionalPhoto(
                ArtworkImageRef(
                    "https://upload.wikimedia.org/wikipedia/commons/thumb/6/6b/Lake_Okanagan_-_panoramio.jpg/960px-Lake_Okanagan_-_panoramio.jpg",
                    R.string.artwork_region_okanagan,
                    R.drawable.region_okanagan,
                ),
                "Jack Borno",
                "https://commons.wikimedia.org/wiki/File:Lake_Okanagan_-_panoramio.jpg",
            ),
            "ca-bc-kamloops" to RegionalPhoto(
                ArtworkImageRef(
                    "https://thumb.wikimedia.org/wikipedia/commons/thumb/3/3f/View_from_Columbia_Lookout,_Kamloops.jpg/960px-View_from_Columbia_Lookout,_Kamloops.jpg",
                    R.string.artwork_region_kamloops,
                    R.drawable.region_kamloops,
                ),
                "Tlönorbis",
                "https://commons.wikimedia.org/wiki/File:View_from_Columbia_Lookout,_Kamloops.jpg",
            ),
        )

        fun forRegion(region: String?): RegionalPhoto? = photos[region]
    }
}
