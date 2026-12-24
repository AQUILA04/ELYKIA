import { TontineDeliverPreviewData, TontineDeliverPreviewDialogComponent } from './tontine-deliver-preview-dialog.component';

describe('TontineDeliverPreviewDialogComponent', () => {
    function create(data: Partial<TontineDeliverPreviewData>) {
        const dialogRef = { close: vi.fn() };
        const component = new TontineDeliverPreviewDialogComponent(dialogRef as any, {
            clientName: 'Ama KOFFI',
            items: [{ id: 1, deliveryId: 1, articleId: 1, articleName: 'Riz', quantity: 2, unitPrice: 15000, totalPrice: 30000 }],
            totalAmount: 30000,
            netContribution: 40000,
            ...data
        });
        return { component, dialogRef };
    }

    it('shows the balance to refund and lets the delivery be confirmed', () => {
        const { component, dialogRef } = create({});

        expect(component.amountDue).toBe(0);
        expect(component.refundableBalance).toBe(10000);
        expect(component.canConfirm).toBe(true);
        component.confirm();
        expect(dialogRef.close).toHaveBeenCalledWith('confirm');
    });

    it('blocks the confirmation while an amount is still to pay', () => {
        const { component, dialogRef } = create({ netContribution: 20000 });

        expect(component.amountDue).toBe(10000);
        expect(component.canConfirm).toBe(false);
        component.confirm();
        expect(dialogRef.close).not.toHaveBeenCalled();

        component.reduce();
        expect(dialogRef.close).toHaveBeenCalledWith('reduce');
    });

    it('refuses to confirm an empty order', () => {
        const { component } = create({ items: [], totalAmount: 0 });

        expect(component.canConfirm).toBe(false);
    });

    it('never shows a ceiling below the net balance', () => {
        const { component } = create({ netContribution: 40000, totalAmount: 30000, ceiling: 25000 });

        expect(component.ceiling).toBe(40000);
        expect(component.ceilingExcess).toBe(0);
        expect(component.canConfirm).toBe(true);
    });

    it('shows the ceiling excess and blocks the delivery', () => {
        const { component } = create({ netContribution: 20000, totalAmount: 62300, ceiling: 25500 });

        expect(component.ceiling).toBe(25500);
        expect(component.ceilingExcess).toBe(36800);
        expect(component.canConfirm).toBe(false);
    });

    it('hides the ceiling when it is unknown', () => {
        const { component } = create({});

        expect(component.ceiling).toBeNull();
        expect(component.ceilingExcess).toBe(0);
    });

    it('uses the remaining after overdue credit as the delivery ceiling', () => {
        const { component } = create({
            netContribution: 10000,
            remainingForDelivery: 7000,
            overdueAmountToSettle: 3000,
            totalAmount: 8000,
        });

        expect(component.netContribution).toBe(7000);
        expect(component.amountDue).toBe(1000);
        expect(component.canConfirm).toBe(false);
    });

    it('lets the cashier confirm a settlement without goods when overdue credit consumes everything', () => {
        const { component } = create({
            canDeliverGoods: false,
            remainingForDelivery: 0,
            overdueAmountToSettle: 10000,
            netContribution: 10000,
        });

        expect(component.canConfirm).toBe(true);
    });
});
