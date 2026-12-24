package com.example.ui.screens.home

import com.example.domain.model.AnimeCategory
import com.example.domain.model.AnimeGenreFilter
import com.example.domain.model.AnimeStatusFilter
import com.example.domain.model.AnimeSummary
import com.example.domain.model.CatalogSortOrder
import com.example.domain.model.PaginationInfo

enum class HomeDisplayMode {
    CAROUSELS,
    FILTERED_GRID,
}

enum class HomeLaneId(
    val title: String,
    val subtitle: String,
    val category: AnimeCategory = AnimeCategory.ALL,
    val genre: AnimeGenreFilter = AnimeGenreFilter.ALL,
    val statusFilter: AnimeStatusFilter = AnimeStatusFilter.ALL,
    val sortOrder: CatalogSortOrder = CatalogSortOrder.POPULAR,
    val year: Int? = null,
    val loadOnStartup: Boolean = false,
) {
    POPULAR(
        title = "Populares ahora",
        subtitle = "Lo más visto en animeav1.com",
        sortOrder = CatalogSortOrder.POPULAR,
        loadOnStartup = true,
    ),
    LATEST_RELEASES(
        title = "Últimos estrenos",
        subtitle = "Episodios y estrenos más recientes",
        sortOrder = CatalogSortOrder.LATEST_RELEASES,
        loadOnStartup = true,
    ),
    ONGOING(
        title = "En emisión ahora",
        subtitle = "Capítulos nuevos cada semana",
        statusFilter = AnimeStatusFilter.ONGOING,
        sortOrder = CatalogSortOrder.POPULAR,
        loadOnStartup = true,
    ),
    MOVIES(
        title = "Películas destacadas",
        subtitle = "Largometrajes animados",
        category = AnimeCategory.MOVIE,
        sortOrder = CatalogSortOrder.POPULAR,
        loadOnStartup = true,
    ),
    TOP_RATED(
        title = "Mejor valorados",
        subtitle = "Mayor puntuación de la comunidad",
        sortOrder = CatalogSortOrder.SCORE,
    ),
    ACTION(
        title = "Acción y adrenalina",
        subtitle = "Combates, ritmo alto y shonen clásico",
        genre = AnimeGenreFilter.ACTION,
        sortOrder = CatalogSortOrder.POPULAR,
    ),
    FANTASY(
        title = "Fantasía y mundos",
        subtitle = "Magia, reinos y aventura épica",
        genre = AnimeGenreFilter.FANTASY,
        sortOrder = CatalogSortOrder.POPULAR,
    ),
    ADVENTURE(
        title = "Aventura sin límites",
        subtitle = "Viajes y exploración",
        genre = AnimeGenreFilter.ADVENTURE,
        sortOrder = CatalogSortOrder.POPULAR,
    ),
    COMEDY(
        title = "Comedia",
        subtitle = "Historias ligeras y humor",
        genre = AnimeGenreFilter.COMEDY,
        sortOrder = CatalogSortOrder.POPULAR,
    ),
    SHONEN(
        title = "Shounen destacado",
        subtitle = "Superación y grandes batallas",
        genre = AnimeGenreFilter.SHONEN,
        sortOrder = CatalogSortOrder.POPULAR,
    ),
    SCIFI(
        title = "Ciencia ficción",
        subtitle = "Futurismo, tecnología y ciberespacio",
        genre = AnimeGenreFilter.SCIFI,
        sortOrder = CatalogSortOrder.POPULAR,
    ),
    DRAMA(
        title = "Drama",
        subtitle = "Tramas intensas y emocionales",
        genre = AnimeGenreFilter.DRAMA,
        sortOrder = CatalogSortOrder.POPULAR,
    ),
    ROMANCE(
        title = "Romance",
        subtitle = "Vínculos e historias sentimentales",
        genre = AnimeGenreFilter.ROMANCE,
        sortOrder = CatalogSortOrder.POPULAR,
    ),
    SEINEN(
        title = "Seinen",
        subtitle = "Tono maduro y psicológico",
        genre = AnimeGenreFilter.SEINEN,
        sortOrder = CatalogSortOrder.POPULAR,
    ),
    OVAS(
        title = "OVAs y especiales",
        subtitle = "Ediciones especiales y episodios extra",
        category = AnimeCategory.OVA,
        sortOrder = CatalogSortOrder.POPULAR,
    ),
}

enum class LaneLoadStatus {
    IDLE,
    LOADING,
    READY,
    ERROR,
}

data class HomeLaneState(
    val id: HomeLaneId,
    val status: LaneLoadStatus = LaneLoadStatus.IDLE,
    val items: List<AnimeSummary> = emptyList(),
    val pagination: PaginationInfo = PaginationInfo(1, 20, 1, 0),
    val errorMessage: String? = null,
)

data class ContinueWatchingItem(
    val slug: String,
    val animeTitle: String,
    val posterUrl: String,
    val categoryId: Int,
    val targetEpisodeNumber: Int,
    val isNextEpisode: Boolean,
    val subtitle: String,
    val progressFraction: Float,
    val sortTimestampMs: Long,
)
