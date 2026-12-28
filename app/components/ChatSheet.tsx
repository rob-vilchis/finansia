"use client";

import { useChatContext } from "../contexts/ChatContext";
import ChatUI from "./ChatUI";
import {
  Sheet,
  SheetContent,
  SheetHeader,
  SheetTitle,
} from "@/components/ui/sheet";
import {
  Drawer,
  DrawerContent,
  DrawerHeader,
  DrawerTitle,
} from "@/components/ui/drawer";
import { useMediaQuery } from "@/hooks/use-media-query";
import { useEffect, useState } from "react";

const titleStyles = "text-lg! font-bold text-ink text-left!";

/** The assistant's conversation. It opens from the question bar or the top bar. */
export default function ChatSheet() {
  const { messages, sendMessage, isSheetOpen, setIsSheetOpen } =
    useChatContext();
  const isDesktop = useMediaQuery("(min-width: 768px)");
  const [mounted, setMounted] = useState(false);

  useEffect(() => {
    setMounted(true);
  }, []);

  if (!mounted) return null;

  if (isDesktop) {
    return (
      <Sheet open={isSheetOpen} onOpenChange={setIsSheetOpen}>
        <SheetContent className="w-[50vw]! sm:max-w-[760px]! bg-app-elevated! border-l! border-edge! p-0! flex! flex-col!">
          <SheetHeader className="px-6 pt-5 pb-4 border-b border-edge-soft space-y-0!">
            <SheetTitle className={titleStyles}>Asistente</SheetTitle>
          </SheetHeader>
          <div className="flex-1 min-h-0 px-5 pb-4">
            <ChatUI messages={messages} sendMessage={sendMessage} />
          </div>
        </SheetContent>
      </Sheet>
    );
  }

  return (
    <Drawer open={isSheetOpen} onOpenChange={setIsSheetOpen}>
      <DrawerContent className="h-[85dvh] flex flex-col bg-app-elevated! border-t! border-edge!">
        <DrawerHeader className="px-5 pt-3 pb-2">
          <DrawerTitle className={titleStyles}>Asistente</DrawerTitle>
        </DrawerHeader>
        <div className="px-4 pb-4 flex-1 min-h-0">
          <ChatUI messages={messages} sendMessage={sendMessage} />
        </div>
      </DrawerContent>
    </Drawer>
  );
}
