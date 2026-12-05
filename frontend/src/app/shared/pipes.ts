import { Pipe, PipeTransform } from '@angular/core';
import { statusClass } from '../core/labels';

/** Денежный формат: 1 250 000,00 ₸ */
@Pipe({ name: 'money', standalone: true })
export class MoneyPipe implements PipeTransform {
  private static readonly fmt = new Intl.NumberFormat('ru-RU', { minimumFractionDigits: 0, maximumFractionDigits: 2 });

  transform(value: number | string | null | undefined, currency = '₸'): string {
    if (value === null || value === undefined || value === '') {
      return '—';
    }
    return MoneyPipe.fmt.format(Number(value)) + (currency ? ' ' + currency : '');
  }
}

/** Числовой формат с разделителем разрядов. */
@Pipe({ name: 'num', standalone: true })
export class NumPipe implements PipeTransform {
  private static readonly fmt = new Intl.NumberFormat('ru-RU', { maximumFractionDigits: 3 });

  transform(value: number | string | null | undefined): string {
    return value === null || value === undefined || value === '' ? '—' : NumPipe.fmt.format(Number(value));
  }
}

/** Перевод кода в название по справочнику: {{ status | label: ORDER_STATUS }} */
@Pipe({ name: 'label', standalone: true })
export class LabelPipe implements PipeTransform {
  transform(code: string | null | undefined, dict: Record<string, string>): string {
    return code ? (dict[code] ?? code) : '—';
  }
}

/** CSS-класс цветовой метки статуса. */
@Pipe({ name: 'statusClass', standalone: true })
export class StatusClassPipe implements PipeTransform {
  transform(status: string | null | undefined): string {
    return statusClass(status);
  }
}

export const SHARED_PIPES = [MoneyPipe, NumPipe, LabelPipe, StatusClassPipe] as const;
