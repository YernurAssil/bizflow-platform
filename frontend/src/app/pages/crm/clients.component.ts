import { Component, OnInit, inject, signal, ChangeDetectionStrategy } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { MatTableModule } from '@angular/material/table';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatDialog } from '@angular/material/dialog';
import { Subject, debounceTime } from 'rxjs';
import { ApiService } from '../../core/api.service';
import { ImportDialogComponent, ImportDialogData } from '../../shared/import-dialog';
import { AuthService } from '../../core/auth.service';
import { Client, Page } from '../../core/models';
import { SEGMENT, SOURCE } from '../../core/labels';
import { SHARED_PIPES } from '../../shared/pipes';
import { ClientDialogComponent } from './client-dialog.component';

@Component({
    selector: 'app-clients',
    imports: [FormsModule, MatTableModule, MatPaginatorModule, MatFormFieldModule, MatInputModule, MatSelectModule,
        MatButtonModule, MatIconModule, ...SHARED_PIPES],
    changeDetection: ChangeDetectionStrategy.Eager,
    template: `
    <div class="page">
      <div class="page-header">
        <h1>{{ 'Клиенты' | t }}</h1>
        @if (auth.has('CLIENT_WRITE')) {
          <button mat-stroked-button (click)="importCsv()"><mat-icon>upload_file</mat-icon> {{ 'Импорт' | t }}</button>
          <button mat-flat-button color="primary" (click)="create()"><mat-icon>person_add</mat-icon> {{ 'Новый клиент' | t }}</button>
        }
      </div>
      <div class="card">
        <div class="filters">
          <mat-form-field>
            <mat-label>{{ 'Поиск' | t }}</mat-label>
            <input matInput [(ngModel)]="q" (ngModelChange)="search$.next()" [placeholder]="'Наименование или e-mail' | t" />
            <mat-icon matSuffix>search</mat-icon>
          </mat-form-field>
          <mat-form-field>
            <mat-label>{{ 'Сегмент' | t }}</mat-label>
            <mat-select [(ngModel)]="segment" (selectionChange)="reload()">
              <mat-option [value]="null">{{ 'Все' | t }}</mat-option>
              @for (s of segments; track s[0]) { <mat-option [value]="s[0]">{{ s[1] }}</mat-option> }
            </mat-select>
          </mat-form-field>
        </div>
        <table mat-table [dataSource]="rows()" class="data">
          <ng-container matColumnDef="name">
            <th mat-header-cell *matHeaderCellDef>{{ 'Клиент' | t }}</th>
            <td mat-cell *matCellDef="let c"><b>{{ c.name }}</b><div class="muted small">{{ c.type === 'PERSON' ? 'Физ. лицо' : 'Юр. лицо / ИП' }}</div></td>
          </ng-container>
          <ng-container matColumnDef="contacts">
            <th mat-header-cell *matHeaderCellDef>{{ 'Контакты' | t }}</th>
            <td mat-cell *matCellDef="let c">{{ c.phone }}<div class="muted small">{{ c.email }}</div></td>
          </ng-container>
          <ng-container matColumnDef="segment">
            <th mat-header-cell *matHeaderCellDef>{{ 'Сегмент' | t }}</th>
            <td mat-cell *matCellDef="let c"><span class="chip" [class.info]="c.segment === 'VIP'">{{ c.segment | label: SEGMENT }}</span></td>
          </ng-container>
          <ng-container matColumnDef="source">
            <th mat-header-cell *matHeaderCellDef>{{ 'Источник' | t }}</th>
            <td mat-cell *matCellDef="let c">{{ c.source | label: SOURCE }}</td>
          </ng-container>
          <ng-container matColumnDef="manager">
            <th mat-header-cell *matHeaderCellDef>{{ 'Менеджер' | t }}</th>
            <td mat-cell *matCellDef="let c">{{ c.managerUsername }}</td>
          </ng-container>
          <ng-container matColumnDef="status">
            <th mat-header-cell *matHeaderCellDef>{{ 'Статус' | t }}</th>
            <td mat-cell *matCellDef="let c"><span class="chip" [class]="'chip ' + (c.status | statusClass)">{{ c.status === 'ACTIVE' ? 'Активный' : 'Неактивный' }}</span></td>
          </ng-container>
          <tr mat-header-row *matHeaderRowDef="cols"></tr>
          <tr mat-row *matRowDef="let row; columns: cols" (click)="open(row)"></tr>
        </table>
        @if (!rows().length) { <div class="empty">{{ 'Клиенты не найдены' | t }}</div> }
        <mat-paginator [length]="total()" [pageSize]="size" [pageSizeOptions]="[10, 20, 50]" (page)="onPage($event)" />
      </div>
    </div>`
})
export class ClientsComponent implements OnInit {
  readonly auth = inject(AuthService);
  private readonly api = inject(ApiService);
  private readonly dialog = inject(MatDialog);
  private readonly router = inject(Router);
  readonly SEGMENT = SEGMENT;
  readonly SOURCE = SOURCE;
  readonly segments = Object.entries(SEGMENT);
  readonly cols = ['name', 'contacts', 'segment', 'source', 'manager', 'status'];
  readonly rows = signal<Client[]>([]);
  readonly total = signal(0);
  readonly search$ = new Subject<void>();
  q = '';
  segment: string | null = null;
  page = 0;
  size = 20;

  ngOnInit(): void {
    this.search$.pipe(debounceTime(300)).subscribe(() => { this.page = 0; this.reload(); });
    this.reload();
  }

  reload(): void {
    this.api.get<Page<Client>>('/clients', { q: this.q, segment: this.segment, page: this.page, size: this.size })
      .subscribe({ next: p => { this.rows.set(p.content); this.total.set(p.totalElements); }, error: this.api.fail });
  }

  onPage(e: PageEvent): void {
    this.page = e.pageIndex;
    this.size = e.pageSize;
    this.reload();
  }

  create(): void {
    this.dialog.open(ClientDialogComponent, { data: null }).afterClosed().subscribe(c => c && this.reload());
  }

  open(c: Client): void {
    this.router.navigate(['/clients', c.id]);
  }

  importCsv(): void {
    const data: ImportDialogData = {
      title: 'Импорт клиентов', endpoint: '/clients/import',
      columns: 'Наименование*, Тип (физ/юр), ИИН/БИН, Телефон, E-mail, Адрес, Сегмент, Источник, Менеджер, Примечание'
    };
    this.dialog.open(ImportDialogComponent, { data, autoFocus: false, width: '720px', maxWidth: '94vw' }).afterClosed().subscribe(() => this.reload());
  }
}
