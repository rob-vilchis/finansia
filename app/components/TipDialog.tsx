"use client";
import { Dialog } from "@radix-ui/themes";
import { CategorySwatch } from "./SpendingList";
import { GlassButton, glassDialogContent } from "./ui/glass";

interface TipDialogProps {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  title: string;
  description: string;
  category?: string;
}

export default function TipDialog({
  open,
  onOpenChange,
  title,
  description,
  category,
}: TipDialogProps) {
  return (
    <Dialog.Root open={open} onOpenChange={onOpenChange}>
      <Dialog.Content maxWidth="440px" className={glassDialogContent}>
        <div className="p-5 sm:p-6">
          <Dialog.Title className="text-xl! font-bold! text-ink leading-tight! m-0!">
            {title}
          </Dialog.Title>
          {category && (
            <p className="mt-1.5 flex items-center gap-2 text-sm text-ink-muted">
              <CategorySwatch name={category} />
              {category}
            </p>
          )}
          <Dialog.Description className="mt-4! text-base! text-ink-muted leading-relaxed! text-pretty m-0">
            {description}
          </Dialog.Description>
          <div className="mt-6 flex justify-end">
            <GlassButton variant="secondary" onClick={() => onOpenChange(false)}>
              Cerrar
            </GlassButton>
          </div>
        </div>
      </Dialog.Content>
    </Dialog.Root>
  );
}
