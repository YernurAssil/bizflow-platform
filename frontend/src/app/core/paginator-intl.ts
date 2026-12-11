import { Injectable, effect, inject } from '@angular/core';
import { MatPaginatorIntl } from '@angular/material/paginator';
import { PreferencesService } from './preferences';

/**
 * Подписи пагинатора Angular Material на языке интерфейса.
 * По умолчанию Material выводит английские подписи («Items per page», «1 – 8 of 8»).
 */
@Injectable()
export class BizflowPaginatorIntl extends MatPaginatorIntl {
  private readonly prefs = inject(PreferencesService);

  constructor() {
    super();
    effect(() => {
      this.prefs.lang();
      this.itemsPerPageLabel = this.prefs.t('Строк на странице');
      this.nextPageLabel = this.prefs.t('Следующая страница');
      this.previousPageLabel = this.prefs.t('Предыдущая страница');
      this.firstPageLabel = this.prefs.t('Первая страница');
      this.lastPageLabel = this.prefs.t('Последняя страница');
      this.changes.next();
    });
  }

  override getRangeLabel = (page: number, pageSize: number, length: number): string => {
    if (length === 0 || pageSize === 0) {
      return this.prefs.t('0 из {n}', length);
    }
    const start = page * pageSize;
    const end = Math.min(start + pageSize, length);
    return this.prefs.t('{a} – {b} из {n}', length).replace('{a}', String(start + 1)).replace('{b}', String(end));
  };
}
