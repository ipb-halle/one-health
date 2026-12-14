import React, {
    ChangeEvent,
    useCallback,
    useContext,
    useRef,
    useState,
} from 'react';
import { dependencyFactory } from '@/app/di';
import { SERVICES } from '@/app/di/service-types';
import { IDocumentService } from '@/core/services/document-service';
import MessageServiceContext from '@/app/providers/messages/message-service.context';

export const useDesktopUpload = () => {
    const fileInputRef = useRef<HTMLInputElement>(null);
    const [isUploading, setIsUploading] = useState(false);

    const { messageService } = useContext(MessageServiceContext);

    const openFilePicker = useCallback(() => {
        fileInputRef.current?.click();
    }, []);

    const handleFileSelect = useCallback(
        async (event: ChangeEvent<HTMLInputElement>) => {
            const file = event.target.files?.[0];

            // A missing message service must not prevent the upload.
            if (!file) return;

            setIsUploading(true);

            try {
                const documentService =
                    dependencyFactory.get<IDocumentService>(
                        SERVICES.IDocumentService,
                    );

                await documentService.uploadDocument(
                    file,
                    messageService,
                );
            } catch {
                // This catch only prevents the async event handler's
                // rejected Promise from becoming an unhandled rejection.
            } finally {
                setIsUploading(false);

                if (fileInputRef.current) {
                    fileInputRef.current.value = '';
                }
            }
        },
        [messageService],
    );

    return {
        fileInputRef,
        isUploading,
        openFilePicker,
        handleFileSelect,
    };
};

interface DesktopUploadInputProps {
    fileInputRef: React.RefObject<HTMLInputElement>;
    onFileSelect: (event: ChangeEvent<HTMLInputElement>) => void;
}

export const DesktopUploadInput: React.FC<
    DesktopUploadInputProps
> = ({ fileInputRef, onFileSelect }) => (
    <input
        ref={fileInputRef}
        type="file"
        style={{ display: 'none' }}
        onChange={onFileSelect}
        accept=".pdf,.csv,.txt"
    />
);