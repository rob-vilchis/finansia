import ChatSheet from "@/app/components/ChatSheet";
import ChatInputFloating from "@/app/components/ChatInputFloating";
import { ToastProvider } from "@/app/components/GenericToast";
import MobileNavbar from "@/app/components/MobileNavbar";
import { Sidebar } from "@/app/components/Sidebar";
import { ChatProvider } from "@/app/contexts/ChatContext";
import { TransactionsProvider } from "@/app/contexts/TransactionsContext";

export default function MainLayout({
  children,
}: {
  children: React.ReactNode;
}) {
  return (
    <ToastProvider>
      <TransactionsProvider>
        <ChatProvider>
          <div className="relative md:hidden z-50">
            <MobileNavbar />
          </div>
          <section className="flex">
            <div className="hidden md:block">
              <Sidebar />
            </div>
            <div className="pt-14 md:pt-0 md:pl-56 w-full min-w-0 bg-app">
              {children}
            </div>
          </section>
          <ChatSheet />
          <ChatInputFloating />
        </ChatProvider>
      </TransactionsProvider>
    </ToastProvider>
  );
}
