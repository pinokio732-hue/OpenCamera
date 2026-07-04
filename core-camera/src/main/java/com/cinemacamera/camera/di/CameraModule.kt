package com.cinemacamera.camera.di

import com.cinemacamera.camera.Camera2Engine
import com.cinemacamera.domain.CameraEngine
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class CameraModule {
    @Binds
    @Singleton
    abstract fun bindCameraEngine(impl: Camera2Engine): CameraEngine
}
