import { Injectable } from '@angular/core';

/**
 * Exclusion entre l'envoi d'une mutation et sa modification sur le téléphone.
 *
 * L'envoi lit la mutation et la retient dans la même section ; une modification passe par la même
 * file. Une mutation retenue ne change plus jusqu'à la réponse du serveur. L'état reste en mémoire :
 * après un arrêt de l'application, rien n'est retenu.
 */
@Injectable({ providedIn: 'root' })
export class OutboxSendGuard {
  private tail: Promise<unknown> = Promise.resolve();
  private readonly sending = new Set<string>();

  /** Exécute les tâches une par une, dans l'ordre des demandes. */
  run<T>(task: () => Promise<T>): Promise<T> {
    const result = this.tail.then(task);
    this.tail = result.catch(() => undefined);
    return result;
  }

  /** Lit les mutations à envoyer et les retient. Celles déjà en cours d'envoi sont écartées. */
  claim<T extends { mutationId: string }>(read: () => Promise<T[]>): Promise<T[]> {
    return this.run(async () => {
      const mutations = (await read()).filter(mutation => !this.sending.has(mutation.mutationId));
      mutations.forEach(mutation => this.sending.add(mutation.mutationId));
      return mutations;
    });
  }

  release(mutations: Array<{ mutationId: string }>): void {
    mutations.forEach(mutation => this.sending.delete(mutation.mutationId));
  }

  isSending(mutationId: string): boolean {
    return this.sending.has(mutationId);
  }
}
