import { EnvironmentProviders, Provider } from '@angular/core';

/**
 * Обычная сборка: демо-режим выключен, запросы идут на настоящий API Gateway.
 * В сборке `--configuration demo` этот файл заменяется на demo.providers.demo.ts (см. angular.json).
 */
export const DEMO = false;
export const demoProviders: (Provider | EnvironmentProviders)[] = [];
