import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { MatPaginatorModule } from '@angular/material/paginator';
import { NgxPermissionsModule } from 'ngx-permissions';
import { Component, OnDestroy, OnInit, ViewEncapsulation } from '@angular/core';
import { User, UserService } from '../service/user.service';
import { PageEvent } from '@angular/material/paginator';
import { Router } from '@angular/router';
import { TokenStorageService } from '@shared/service/token-storage.service';
import { AlertService } from '@shared/service/alert.service';

interface UserListState {
  searchTerm: string;
  currentPage: number;
  pageSize: number;
}

@Component({
  selector: 'app-user-list',
  templateUrl: './user-list.component.html',
  styleUrls: ['./user-list.component.scss'],
  encapsulation: ViewEncapsulation.None,
  standalone: true,
  imports: [CommonModule, FormsModule, RouterModule, MatPaginatorModule, NgxPermissionsModule],
})
export class UserListComponent implements OnInit, OnDestroy {
  private readonly STATE_KEY = 'userListState';
  private dateIntervalId?: ReturnType<typeof setInterval>;

  users: User[] = [];
  selectedUsers = new Set<number>();
  isAllSelected = false;
  currentPage = 0;
  pageSize = 10;
  totalElement = 0;
  isLoading = true;
  searchTerm = '';

  currentDate = new Date();
  lastUpdate = new Date();

  constructor(
    private userService: UserService,
    private router: Router,
    private tokenStorage: TokenStorageService,
    private alertService: AlertService
  ) {
    this.tokenStorage.checkConnectedUser();
  }

  ngOnInit(): void {
    this.restoreState();
    this.loadUsers();
    this.dateIntervalId = setInterval(() => {
      this.currentDate = new Date();
    }, 1000);
  }

  ngOnDestroy(): void {
    this.saveState();
    if (this.dateIntervalId) {
      clearInterval(this.dateIntervalId);
    }
  }

  loadUsers(): void {
    this.isLoading = true;
    this.userService.getUser(this.currentPage, this.pageSize, this.searchTerm).subscribe({
      next: (data) => {
        this.users = data.data?.content ?? [];
        this.totalElement = data.data?.page?.totalElements ?? data.data?.totalElements ?? 0;
        this.selectedUsers.clear();
        this.isAllSelected = false;
        this.lastUpdate = new Date();
        this.isLoading = false;
        this.saveState();
      },
      error: (err) => {
        console.error('Erreur lors du chargement des utilisateurs', err);
        this.alertService.showError('Erreur de communication avec le serveur');
        this.isLoading = false;
      }
    });
  }

  onSearch(): void {
    this.currentPage = 0;
    this.saveState();
    this.loadUsers();
  }

  clearSearch(): void {
    this.searchTerm = '';
    this.currentPage = 0;
    this.saveState();
    this.loadUsers();
  }

  resetFilters(): void {
    this.searchTerm = '';
    this.currentPage = 0;
    this.saveState();
    this.loadUsers();
  }

  refresh(): void {
    this.loadUsers();
  }

  onPageChange(event: PageEvent): void {
    this.currentPage = event.pageIndex;
    this.pageSize = event.pageSize;
    this.saveState();
    this.loadUsers();
  }

  isUserActive(user: User): boolean {
    return user.state === 'ENABLED' || user.active === true;
  }

  getStatusLabel(user: User): string {
    return this.isUserActive(user) ? 'Actif' : 'Inactif';
  }

  getStatusBadgeClass(user: User): string {
    return this.isUserActive(user) ? 'status-active' : 'status-inactive';
  }

  toggleActive(user: User): void {
    const active = this.isUserActive(user);
    const action = active ? 'désactiver' : 'activer';
    this.alertService.showConfirmation('Confirmation', `Voulez-vous vraiment ${action} cet utilisateur ?`)
      .then((result) => {
        if (!result) {
          return;
        }
        const request = active
          ? this.userService.deactivateUser(user.id)
          : this.userService.activateUser(user.id);
        request.subscribe({
          next: () => {
            this.alertService.showDefaultSucces(`Utilisateur ${active ? 'désactivé' : 'activé'} avec succès.`);
            this.loadUsers();
          },
          error: (err) => {
            this.alertService.showError(err?.error?.message || 'Erreur lors de l\'action.');
          }
        });
      });
  }

  toggleSelection(user: User): void {
    if (this.selectedUsers.has(user.id)) {
      this.selectedUsers.delete(user.id);
    } else {
      this.selectedUsers.add(user.id);
    }
    this.updateAllSelectedState();
  }

  toggleAllSelection(): void {
    if (this.isAllSelected) {
      this.selectedUsers.clear();
    } else {
      this.users.forEach(user => this.selectedUsers.add(user.id));
    }
    this.updateAllSelectedState();
  }

  private updateAllSelectedState(): void {
    this.isAllSelected = this.users.length > 0 && this.users.every(user => this.selectedUsers.has(user.id));
  }

  requirePasswordChangeSelected(): void {
    if (this.selectedUsers.size === 0) {
      return;
    }

    const count = this.selectedUsers.size;
    this.alertService.showConfirmation(
      'Exiger le changement de mot de passe',
      `Les ${count} utilisateur(s) sélectionné(s) devront changer leur mot de passe à la prochaine connexion. Continuer ?`
    ).then((confirmed) => {
      if (!confirmed) {
        return;
      }

      this.userService.requirePasswordChangeBulk(Array.from(this.selectedUsers)).subscribe({
        next: () => {
          this.alertService.showDefaultSucces(
            `Changement de mot de passe requis pour ${count} utilisateur(s).`
          );
          this.selectedUsers.clear();
          this.isAllSelected = false;
          this.loadUsers();
        },
        error: (err) => {
          this.alertService.showError(err?.error?.message || 'Erreur lors de la mise à jour.');
        },
      });
    });
  }

  addUser(): void {
    this.saveState();
    this.router.navigate(['/user/add']);
  }

  viewDetails(id: number): void {
    this.saveState();
    this.router.navigate(['/user/details', id]);
  }

  editUser(id: number): void {
    this.saveState();
    this.router.navigate(['/user/add', id]);
  }

  deleteUser(id: number): void {
    this.alertService.showDeleteConfirmation('Voulez-vous vraiment supprimer cet utilisateur ?')
      .then(result => {
        if (result) {
          this.userService.deleteUser(id).subscribe({
            next: () => {
              this.alertService.showDefaultSucces('L\'utilisateur a été supprimé avec succès');
              this.loadUsers();
            },
            error: () => {
              this.alertService.showDefaultError('Erreur lors de la suppression de l\'utilisateur');
            }
          });
        }
      });
  }

  private saveState(): void {
    const state: UserListState = {
      searchTerm: this.searchTerm,
      currentPage: this.currentPage,
      pageSize: this.pageSize
    };
    sessionStorage.setItem(this.STATE_KEY, JSON.stringify(state));
  }

  private restoreState(): void {
    const saved = sessionStorage.getItem(this.STATE_KEY);
    if (!saved) {
      return;
    }
    try {
      const state = JSON.parse(saved) as UserListState;
      this.searchTerm = state.searchTerm ?? '';
      this.currentPage = state.currentPage ?? 0;
      this.pageSize = state.pageSize ?? 10;
    } catch (e) {
      console.error('Erreur restauration état liste utilisateurs', e);
    }
  }
}
